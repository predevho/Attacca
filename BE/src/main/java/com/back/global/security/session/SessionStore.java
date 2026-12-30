package com.back.global.security.session;

import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * 기기별 로그인 세션 저장소(Redis).
 *
 * <pre>
 * auth:session:{sid}          Hash  memberId, currentHash, previousHash, rotatedAt, createdAt, lastUsedAt, device, clientType
 * auth:session:member:{id}    Set   회원의 sid 목록
 * </pre>
 *
 * <p>세션이 끝나면 {@link #ENDED_CHANNEL}로 {@code sid}를 알린다. 그 세션의 채팅 연결을 가진 서버가 듣고 끊는다.
 *
 * <p>한 동작은 Lua 하나로 처리한다. 읽고 쓰기를 나누면 동시에 온 두 재발급이 모두 "현재 토큰"으로 판정된다.
 * Redis에 닿지 못하면 503으로 거부한다.
 */
@Component
@RequiredArgsConstructor
public class SessionStore {

    /** 교체 직후 직전 토큰을 받아 주는 시간. 동시에 보낸 요청과 느린 회선의 재시도를 살린다. */
    static final Duration GRACE = Duration.ofSeconds(30);

    public static final String ENDED_CHANNEL = "auth:session:ended";
    static final String MEMBER_ID = "memberId";

    private static final List<String> SESSION_FIELDS =
            List.of("device", "clientType", "createdAt", "lastUsedAt");

    private static final String SESSION_PREFIX = "auth:session:";
    private static final String MEMBER_PREFIX = "auth:session:member:";

    /** 목록의 만료는 늘리기만 한다. 목록이 세션보다 먼저 사라지면 전체 로그아웃에서 그 세션이 빠진다. */
    private static final DefaultRedisScript<Long> CREATE = script(Long.class, """
            redis.call('HSET', KEYS[1], 'memberId', ARGV[1], 'currentHash', ARGV[2],
                'createdAt', ARGV[3], 'lastUsedAt', ARGV[3], 'device', ARGV[6], 'clientType', ARGV[7])
            redis.call('EXPIREAT', KEYS[1], ARGV[4])
            redis.call('SADD', KEYS[2], ARGV[8])
            if redis.call('EXPIRETIME', KEYS[2]) < tonumber(ARGV[5]) then
                redis.call('EXPIREAT', KEYS[2], ARGV[5])
            end
            return 1
            """);

    /** 유예 시간은 Redis 시계로만 잰다. 서버가 여러 대여도 같은 기준을 쓴다. */
    private static final DefaultRedisScript<String> ROTATE = script(String.class, """
            local s = redis.call('HMGET', KEYS[1], 'memberId', 'createdAt', 'currentHash', 'previousHash', 'rotatedAt')
            if s[1] ~= ARGV[1] or s[2] ~= ARGV[2] then return 'INVALID' end
            local time = redis.call('TIME')
            local nowMillis = time[1] * 1000 + math.floor(time[2] / 1000)
            if s[3] == ARGV[3] then
                if tonumber(ARGV[5]) <= tonumber(time[1]) then return 'INVALID' end
                redis.call('HSET', KEYS[1], 'currentHash', ARGV[4], 'previousHash', ARGV[3],
                    'rotatedAt', string.format('%.0f', nowMillis), 'lastUsedAt', time[1])
                redis.call('EXPIREAT', KEYS[1], ARGV[5])
                if redis.call('EXPIRETIME', KEYS[2]) < tonumber(ARGV[5]) then
                    redis.call('EXPIREAT', KEYS[2], ARGV[5])
                end
                return 'ROTATED'
            end
            if s[4] == ARGV[3] and nowMillis - tonumber(s[5]) <= tonumber(ARGV[6]) then return 'GRACE' end
            redis.call('DEL', KEYS[1])
            redis.call('SREM', KEYS[2], ARGV[7])
            redis.call('PUBLISH', ARGV[8], ARGV[7])
            return 'REUSED'
            """);

    private static final DefaultRedisScript<Long> REVOKE = script(Long.class, """
            if redis.call('HGET', KEYS[1], 'memberId') ~= ARGV[1] then return 0 end
            redis.call('DEL', KEYS[1])
            redis.call('SREM', KEYS[2], ARGV[2])
            redis.call('PUBLISH', ARGV[3], ARGV[2])
            return 1
            """);

    private static final DefaultRedisScript<Long> REVOKE_ALL = script(Long.class, """
            for _, sid in ipairs(redis.call('SMEMBERS', KEYS[1])) do
                redis.call('DEL', ARGV[1] .. sid)
                redis.call('PUBLISH', ARGV[2], sid)
            end
            return redis.call('DEL', KEYS[1])
            """);

    private final StringRedisTemplate redis;

    public void create(NewSession session) {
        run(() -> redis.execute(CREATE, keys(session.sid(), session.memberId()),
                session.memberId().toString(), session.refreshHash(), seconds(session.createdAt()),
                seconds(session.expiresAt()), seconds(session.latestEnd()), session.device(),
                session.clientType().name(), session.sid()));
    }

    /**
     * 제출된 refresh가 현재 토큰이면 새 토큰으로 바꾼다.
     *
     * @param loggedInAt refresh에 적힌 로그인 시각. 저장된 값과 다르면 거절한다
     */
    public RotateResult rotate(String sid, Long memberId, Instant loggedInAt, String presentedHash,
            String newHash, Instant newExpiresAt) {
        return RotateResult.valueOf(run(() -> redis.execute(ROTATE, keys(sid, memberId),
                memberId.toString(), seconds(loggedInAt), presentedHash, newHash, seconds(newExpiresAt),
                Long.toString(GRACE.toMillis()), sid, ENDED_CHANNEL)));
    }

    /** 회원이 로그인해 둔 기기. 기간이 지나 사라진 세션은 목록에서도 지운다. */
    public List<LoginSession> findAll(Long memberId) {
        return run(() -> {
            List<LoginSession> sessions = new ArrayList<>();
            for (String sid : redis.opsForSet().members(MEMBER_PREFIX + memberId)) {
                List<String> values = redis.<String, String>opsForHash().multiGet(key(sid), SESSION_FIELDS);
                if (values.get(0) == null) {
                    redis.opsForSet().remove(MEMBER_PREFIX + memberId, sid);
                    continue;
                }
                sessions.add(new LoginSession(sid, values.get(0), ClientType.valueOf(values.get(1)),
                        instant(values.get(2)), instant(values.get(3))));
            }
            return sessions;
        });
    }

    /** 한 기기의 로그인을 끝낸다. 그 회원의 세션이 아니면 아무것도 하지 않는다. */
    public void revoke(String sid, Long memberId) {
        run(() -> redis.execute(REVOKE, keys(sid, memberId), memberId.toString(), sid, ENDED_CHANNEL));
    }

    /** 회원의 모든 기기에서 로그인을 끝낸다. */
    public void revokeAll(Long memberId) {
        run(() -> redis.execute(REVOKE_ALL, List.of(MEMBER_PREFIX + memberId), SESSION_PREFIX,
                ENDED_CHANNEL));
    }

    static String key(String sid) {
        return SESSION_PREFIX + sid;
    }

    private static List<String> keys(String sid, Long memberId) {
        return List.of(key(sid), MEMBER_PREFIX + memberId);
    }

    private static String seconds(Instant instant) {
        return Long.toString(instant.getEpochSecond());
    }

    private static Instant instant(String seconds) {
        return Instant.ofEpochSecond(Long.parseLong(seconds));
    }

    private static <T> DefaultRedisScript<T> script(Class<T> resultType, String source) {
        return new DefaultRedisScript<>(source, resultType);
    }

    private static <T> T run(Supplier<T> action) {
        try {
            return action.get();
        } catch (DataAccessException e) {
            throw new BusinessException(ErrorCode.TOKEN_STORE_UNAVAILABLE, e);
        }
    }
}
