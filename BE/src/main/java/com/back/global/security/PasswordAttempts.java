package com.back.global.security;

import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * 비밀번호를 맞혀 보는 횟수를 제한한다. 규칙: DOMAIN-MEMBER-STATUTE §3.1.
 *
 * <p>{@code auth:password:attempts:{대상의 SHA-256}}에 횟수를 두고, 첫 시도부터 15분 뒤에 지운다.
 *
 * <p>비밀번호를 확인하기 <b>전에</b> 센다. 틀린 뒤에 세면 한꺼번에 보낸 요청이 모두 확인을 통과한 다음에야
 * 횟수가 오른다. 맞으면 지우므로 결국 실패만 남는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PasswordAttempts {

    static final int LIMIT = 10;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private static final String PREFIX = "auth:password:attempts:";

    /**
     * 막혔으면 풀릴 때까지 남은 밀리초를 음수로, 아니면 이번 횟수가 지워질 시각을 준다.
     * 횟수와 만료를 함께 정해 만료 없는 키가 남지 않게 한다.
     */
    private static final DefaultRedisScript<Long> START = new DefaultRedisScript<>("""
            if tonumber(redis.call('GET', KEYS[1]) or 0) >= tonumber(ARGV[1]) then
                return -math.max(redis.call('PTTL', KEYS[1]), 1)
            end
            if redis.call('INCR', KEYS[1]) == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[2]) end
            return redis.call('PEXPIRETIME', KEYS[1])
            """, Long.class);

    /** 셀 때의 횟수가 이미 지워지고 새로 세는 중이면 줄이지 않는다. 지워진 시각이 같은지로 가려낸다. */
    private static final DefaultRedisScript<Long> CANCEL = new DefaultRedisScript<>("""
            if redis.call('PEXPIRETIME', KEYS[1]) == tonumber(ARGV[1]) then return redis.call('DECR', KEYS[1]) end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;

    /**
     * 횟수를 세고 비밀번호를 확인한다. 맞으면 횟수를 지운다.
     *
     * @param verify 맞으면 값을, 틀리면 빈 값을 돌려준다. 예외를 던지면 틀린 것이 아니므로 세지 않는다
     * @throws BusinessException 막혔으면 429, Redis에 닿지 못하면 503
     */
    public <T> Optional<T> check(String target, Supplier<Optional<T>> verify) {
        String key = PREFIX + Sha256.hex(target);
        long started = run(() -> redis.execute(START, List.of(key),
                Integer.toString(LIMIT), Long.toString(WINDOW.toMillis())));
        if (started < 0) {
            long minutes = Math.ceilDiv(-started, Duration.ofMinutes(1).toMillis());
            throw new BusinessException(ErrorCode.TOO_MANY_PASSWORD_ATTEMPTS,
                    "비밀번호를 여러 번 틀렸습니다. " + minutes + "분 뒤에 다시 시도해 주세요.");
        }

        Optional<T> verified;
        try {
            verified = verify.get();
        } catch (RuntimeException e) {
            cancel(key, started);
            throw e;
        }
        if (verified.isPresent()) {
            run(() -> redis.delete(key));
        }
        return verified;
    }

    public void clear(String target) {
        run(() -> redis.delete(PREFIX + Sha256.hex(target)));
    }

    private void cancel(String key, long started) {
        try {
            redis.execute(CANCEL, List.of(key), Long.toString(started));
        } catch (DataAccessException e) {
            log.warn("비밀번호 확인 횟수를 되돌리지 못했습니다.", e);
        }
    }

    private static <T> T run(Supplier<T> action) {
        try {
            return action.get();
        } catch (DataAccessException e) {
            throw new BusinessException(ErrorCode.TOKEN_STORE_UNAVAILABLE, e);
        }
    }
}
