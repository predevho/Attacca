package com.back.global.security.session;

import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import io.lettuce.core.ClientOptions;
import io.lettuce.core.ClientOptions.DisconnectedBehavior;
import io.lettuce.core.RedisCommandExecutionException;
import io.lettuce.core.RedisLoadingException;
import io.lettuce.core.SocketOptions;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 로그인 세션이 아직 살아 있는지 확인한다. 모든 요청에서 불린다.
 *
 * <p>Redis가 멈췄을 때 모든 요청이 함께 멈추면 안 된다. 그래서 200ms까지만 기다리는 연결을 따로 쓰고,
 * 연달아 실패하면 잠시 묻지 않는다. 이때는 {@link Result#UNKNOWN}으로 답하고, 부르는 쪽은 로그인을 유지한다.
 * 연결은 되는데 답이 이상하면(잘못된 자료형, 권한 오류 등) 503으로 거절한다.
 */
@Slf4j
@Component
public class SessionChecker {

    public enum Result { ALIVE, ENDED, UNKNOWN }

    private static final Duration TIMEOUT = Duration.ofMillis(200);
    private static final int FAILURES_TO_PAUSE = 3;
    private static final Duration PAUSE = Duration.ofSeconds(5);

    private final LettuceConnectionFactory connections;
    private final StringRedisTemplate redis;
    private final Counter skipped;

    private final AtomicInteger failures = new AtomicInteger();
    /** 쉬는 동안 다시 물어볼 시각({@link System#nanoTime()}). */
    private final AtomicLong retryAt = new AtomicLong();

    /** 주소·비밀번호·TLS는 기본 연결의 것을 쓴다. 빈으로 등록하면 기본 연결이 만들어지지 않는다. */
    public SessionChecker(LettuceConnectionFactory defaultConnections, MeterRegistry meters) {
        var client = LettuceClientConfiguration.builder()
                .commandTimeout(TIMEOUT)
                .shutdownTimeout(Duration.ZERO)
                .clientOptions(ClientOptions.builder()
                        .disconnectedBehavior(DisconnectedBehavior.REJECT_COMMANDS)
                        .socketOptions(SocketOptions.builder().connectTimeout(TIMEOUT).build())
                        .build());
        if (defaultConnections.isUseSsl()) {
            client.useSsl();
        }
        this.connections = new LettuceConnectionFactory(
                defaultConnections.getStandaloneConfiguration(), client.build());
        this.connections.start();
        this.redis = new StringRedisTemplate(connections);
        this.skipped = Counter.builder("auth.session.check.skipped")
                .description("Redis에 닿지 못해 로그인 세션 확인을 건너뛴 횟수")
                .register(meters);
    }

    public Result check(String sid, Long memberId) {
        if (!mayAsk()) {
            return skip();
        }
        try {
            Object owner = redis.opsForHash().get(SessionStore.key(sid), SessionStore.MEMBER_ID);
            reached();
            return memberId.toString().equals(owner) ? Result.ALIVE : Result.ENDED;
        } catch (DataAccessException e) {
            if (!isUnreachable(e)) {
                reached();
                throw new BusinessException(ErrorCode.TOKEN_STORE_UNAVAILABLE, e);
            }
            retryAt.set(System.nanoTime() + PAUSE.toNanos());
            if (failures.incrementAndGet() == FAILURES_TO_PAUSE) {
                log.warn("Redis에 닿지 못해 로그인 세션 확인을 건너뜁니다.", e);
            }
            return skip();
        }
    }

    /** 쉬는 시간이 지나면 한 요청만 다시 물어본다. */
    private boolean mayAsk() {
        if (failures.get() < FAILURES_TO_PAUSE) {
            return true;
        }
        long at = retryAt.get();
        long now = System.nanoTime();
        return now - at >= 0 && retryAt.compareAndSet(at, now + PAUSE.toNanos());
    }

    /** 오류라도 답이 왔으면 닿은 것이므로 쉬기를 끝낸다. */
    private void reached() {
        if (failures.getAndSet(0) >= FAILURES_TO_PAUSE) {
            log.info("로그인 세션 확인을 다시 시작합니다.");
        }
    }

    private Result skip() {
        skipped.increment();
        return Result.UNKNOWN;
    }

    /** Redis가 명령을 받아 오류로 답했다면 닿은 것이다. 다만 막 켜져 자료를 읽는 중이면 아직 쓸 수 없다. */
    private static boolean isUnreachable(DataAccessException e) {
        return !(e instanceof RedisSystemException
                && e.getCause() instanceof RedisCommandExecutionException
                && !(e.getCause() instanceof RedisLoadingException));
    }

    @PreDestroy
    void close() {
        connections.destroy();
    }
}
