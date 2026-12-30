package com.back.domain.member.email;

import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.security.Sha256;
import com.back.global.security.jwt.JwtProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * 이메일 확인 코드와 증표(Redis). 규칙: DOMAIN-MEMBER-STATUTE §3.1.
 *
 * <pre>
 * auth:email:code:{용도}:{이메일}   Hash  code, failures, subject   10분
 * auth:email:ticket:{증표}         Hash  purpose, email, subject   30분
 * auth:email:wait:{이메일}         다시 보낼 수 있을 때까지           60초
 * auth:email:day:{이메일}          하루 동안 보낸 수
 * auth:email:minute|hour:{용도}    서버 전체에서 보낸 수
 * </pre>
 *
 * <p>이메일과 증표는 SHA-256으로 바꿔 키에 쓴다. 코드는 여섯 자리뿐이라 해시만으로는 모두 맞혀 볼 수 있어 HMAC을 쓴다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EmailCodeStore {

    public static final Duration CODE_TTL = Duration.ofMinutes(10);
    public static final Duration TICKET_TTL = Duration.ofMinutes(30);
    public static final Duration RESEND_AFTER = Duration.ofSeconds(60);
    static final int MAX_FAILURES = 5;
    static final int MAX_PER_DAY = 10;

    private static final String PREFIX = "auth:email:";
    private static final long BUSY = -1;

    /** 하나라도 넘으면 아무것도 세지 않는다. 0이면 보내도 되고, 양수면 기다릴 밀리초다. */
    private static final DefaultRedisScript<Long> RESERVE = script(Long.class, """
            local wait = redis.call('PTTL', KEYS[1])
            if wait > 0 then return wait end
            if tonumber(redis.call('GET', KEYS[2]) or 0) >= tonumber(ARGV[2]) then
                return math.max(redis.call('PTTL', KEYS[2]), 1)
            end
            if tonumber(redis.call('GET', KEYS[3]) or 0) >= tonumber(ARGV[3])
                or tonumber(redis.call('GET', KEYS[4]) or 0) >= tonumber(ARGV[4]) then return -1 end
            redis.call('SET', KEYS[1], '1', 'PX', ARGV[1])
            for i, seconds in ipairs({86400, 60, 3600}) do
                if redis.call('INCR', KEYS[i + 1]) == 1 then redis.call('EXPIRE', KEYS[i + 1], seconds) end
            end
            return 0
            """);

    private static final DefaultRedisScript<Long> SAVE = script(Long.class, """
            redis.call('DEL', KEYS[1])
            for i = 2, #ARGV, 2 do redis.call('HSET', KEYS[1], ARGV[i], ARGV[i + 1]) end
            return redis.call('PEXPIRE', KEYS[1], ARGV[1])
            """);

    /**
     * 맞으면 증표를 저장하고 코드를 지운다. 둘을 나누면 그 사이 실패했을 때 맞는 코드를 다시 쓸 수 없다.
     * 정해진 횟수만큼 틀리면 맞는 코드도 못 쓰게 지운다.
     */
    private static final DefaultRedisScript<Boolean> VERIFY = script(Boolean.class, """
            local s = redis.call('HMGET', KEYS[1], 'code', 'subject')
            if not s[1] then return 0 end
            if s[1] == ARGV[1] then
                redis.call('HSET', KEYS[2], 'purpose', ARGV[4], 'email', ARGV[5], 'subject', s[2])
                redis.call('PEXPIRE', KEYS[2], ARGV[3])
                redis.call('DEL', KEYS[1])
                return 1
            end
            if redis.call('HINCRBY', KEYS[1], 'failures', 1) >= tonumber(ARGV[2]) then redis.call('DEL', KEYS[1]) end
            return 0
            """);

    private final StringRedisTemplate redis;
    private final EmailCodeProperties limits;
    private final JwtProperties secret;
    private final SecureRandom random = new SecureRandom();

    /** 메일 한 통을 보낼 자리를 잡는다. 가입한 이메일인지와 상관없이 똑같이 센다. */
    public void reserve(EmailPurpose purpose, String email) {
        String owner = Sha256.hex(email);
        long wait = run(() -> redis.execute(RESERVE,
                List.of(PREFIX + "wait:" + owner, PREFIX + "day:" + owner,
                        PREFIX + "minute:" + purpose, PREFIX + "hour:" + purpose),
                Long.toString(RESEND_AFTER.toMillis()), Integer.toString(MAX_PER_DAY),
                Integer.toString(limits.maxPerMinute()), Integer.toString(limits.maxPerHour())));
        if (wait == BUSY) {
            log.error("이메일 코드 발송이 서버 전체 한도에 닿았습니다. 용도={}", purpose);
            throw new BusinessException(ErrorCode.MAIL_UNAVAILABLE);
        }
        if (wait > 0) {
            throw new BusinessException(ErrorCode.TOO_MANY_EMAIL_CODES,
                    "메일을 너무 자주 요청했습니다. " + waitText(wait) + " 뒤에 다시 시도해 주세요.");
        }
    }

    /** 새 코드를 만든다. 앞서 보낸 코드는 쓸 수 없게 된다. */
    public String createCode(EmailPurpose purpose, String email, String subject) {
        String code = "%06d".formatted(random.nextInt(1_000_000));
        saveCode(purpose, email, hmac(purpose, email, code), subject);
        return code;
    }

    /**
     * 코드를 보내지 않는 이메일에도 맞힐 수 없는 기록을 남긴다.
     * 없으면 요청에 걸리는 시간으로 가입한 이메일인지 짐작할 수 있다.
     */
    public void createUnusableCode(EmailPurpose purpose, String email) {
        saveCode(purpose, email, "none", "");
    }

    private void saveCode(EmailPurpose purpose, String email, String code, String subject) {
        run(() -> redis.execute(SAVE, List.of(codeKey(purpose, email)), Long.toString(CODE_TTL.toMillis()),
                "code", code, "subject", subject));
    }

    /**
     * 코드를 확인하고, 이메일을 확인했다는 증표를 준다. 증표의 원래 값은 저장하지 않는다.
     * 틀렸는지, 시간이 지났는지, 보낸 적이 없는지는 구분해 알리지 않는다.
     */
    public String verify(EmailPurpose purpose, String email, String code) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        boolean matched = run(() -> redis.execute(VERIFY, List.of(codeKey(purpose, email), ticketKey(ticket)),
                hmac(purpose, email, code), Integer.toString(MAX_FAILURES),
                Long.toString(TICKET_TTL.toMillis()), purpose.name(), email));
        if (!matched) {
            throw new BusinessException(ErrorCode.EMAIL_CODE_INVALID);
        }
        return ticket;
    }

    /** 증표를 읽는다. 뒤이은 처리가 실패하면 다시 쓸 수 있도록 지우지는 않는다. */
    public VerifiedEmail readTicket(EmailPurpose purpose, String ticket) {
        List<String> values = run(() -> redis.<String, String>opsForHash()
                .multiGet(ticketKey(ticket), List.of("purpose", "email", "subject")));
        return Optional.of(values).filter(found -> purpose.name().equals(found.get(0)))
                .map(found -> new VerifiedEmail(found.get(1), found.get(2)))
                .orElseThrow(() -> new BusinessException(ErrorCode.EMAIL_TICKET_EXPIRED));
    }

    public void deleteTicket(String ticket) {
        run(() -> redis.delete(ticketKey(ticket)));
    }

    private String hmac(EmailPurpose purpose, String email, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(
                    ("email-code:" + purpose + ":" + email + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC을 쓸 수 없다", e);
        }
    }

    private static String waitText(long millis) {
        long seconds = Math.ceilDiv(millis, 1000L);
        if (seconds <= 60) {
            return seconds + "초";
        }
        long minutes = Math.ceilDiv(seconds, 60L);
        return minutes <= 60 ? minutes + "분" : Math.ceilDiv(minutes, 60L) + "시간";
    }

    private static String codeKey(EmailPurpose purpose, String email) {
        return PREFIX + "code:" + purpose + ":" + Sha256.hex(email);
    }

    private static String ticketKey(String ticket) {
        return PREFIX + "ticket:" + Sha256.hex(ticket);
    }

    private static <T> DefaultRedisScript<T> script(Class<T> type, String text) {
        return new DefaultRedisScript<>(text, type);
    }

    private static <T> T run(Supplier<T> action) {
        try {
            return action.get();
        } catch (DataAccessException e) {
            throw new BusinessException(ErrorCode.TOKEN_STORE_UNAVAILABLE, e);
        }
    }
}
