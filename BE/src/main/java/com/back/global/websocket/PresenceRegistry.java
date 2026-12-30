package com.back.global.websocket;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.connection.StringRedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.stereotype.Component;

/**
 * 누가 접속해 있는지를 모든 서버가 함께 보는 Redis에 둔다.
 *
 * <p>회원마다 열린 연결들을 만료 시각과 함께 보관한다(정렬된 집합). 한 회원이 탭이나 기기를 여러 개 쓸 수 있어
 * 만료되지 않은 연결이 하나라도 있으면 접속한 것이다. 연결을 가진 서버가 주기적으로 만료를 늦추므로,
 * 서버가 갑자기 꺼져도 {@link #TTL}이 지나면 저절로 오프라인이 된다.
 *
 * <p>Redis에 닿지 못하면 모두 오프라인으로 보인다. 접속 표시 때문에 채팅을 막지는 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PresenceRegistry {

    static final Duration TTL = Duration.ofSeconds(90);
    private static final String KEY = "chat:presence:";

    private final StringRedisTemplate redis;
    private final Clock clock;

    public void connected(Long memberId, String socketId) {
        keepAlive(Map.of(socketId, memberId));
    }

    /** 이 서버에 열려 있는 연결들의 만료를 늦춘다. Redis가 비워졌어도 여기서 다시 채워진다. */
    public void keepAlive(Map<String, Long> ownersBySocket) {
        if (ownersBySocket.isEmpty()) {
            return;
        }
        long now = clock.millis();
        try {
            pipeline(connection -> ownersBySocket.forEach((socketId, memberId) -> {
                String key = KEY + memberId;
                connection.zAdd(key, now + TTL.toMillis(), socketId);
                connection.zRemRangeByScore(key, 0, now);
                connection.expire(key, TTL.toSeconds());
            }));
        } catch (DataAccessException e) {
            log.warn("접속 상태를 저장하지 못했습니다. 원인={}", e.toString());
        }
    }

    /** @return 접속으로 세어 둔 연결이었으면 true. 같은 연결을 두 번 빼지 않는다. */
    public boolean disconnected(Long memberId, String socketId) {
        try {
            Long removed = redis.opsForZSet().remove(KEY + memberId, socketId);
            return removed != null && removed > 0;
        } catch (DataAccessException e) {
            log.warn("접속 상태를 지우지 못했습니다. 잠시 뒤 저절로 만료됩니다. 원인={}", e.toString());
            return false;
        }
    }

    public boolean isOnline(Long memberId) {
        return !onlineAmong(Set.of(memberId)).isEmpty();
    }

    public Set<Long> onlineAmong(Set<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return Set.of();
        }
        List<Long> ids = List.copyOf(memberIds);
        long now = clock.millis();
        try {
            List<Object> open = pipeline(connection -> ids.forEach(
                    id -> connection.zCount(KEY + id, now + 1, Double.POSITIVE_INFINITY)));
            return IntStream.range(0, ids.size()).filter(i -> (Long) open.get(i) > 0)
                    .mapToObj(ids::get).collect(Collectors.toSet());
        } catch (DataAccessException e) {
            log.warn("접속 상태를 읽지 못해 모두 오프라인으로 봅니다. 원인={}", e.toString());
            return Set.of();
        }
    }

    private interface Commands {
        void run(StringRedisConnection connection);
    }

    /** 명령을 한꺼번에 보낸다. 방 목록처럼 여러 회원을 볼 때 회원 수만큼 왕복하지 않는다. */
    private List<Object> pipeline(Commands commands) {
        return redis.executePipelined((RedisCallback<Object>) connection -> {
            commands.run((StringRedisConnection) connection);
            return null;
        });
    }
}
