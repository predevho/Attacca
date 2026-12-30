package com.back.global.security.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.security.session.SessionChecker.Result;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

/** Redis가 느리거나 멈춘 상황을 진짜로 만들어 확인한다. 다른 테스트의 Redis를 멈추지 않도록 따로 띄운다. */
class SessionCheckerTest {

    private static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);
    private static LettuceConnectionFactory connections;
    private static StringRedisTemplate redis;

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private SessionChecker checker;

    @BeforeAll
    static void startRedis() {
        REDIS.start();
        connections = connectionsTo(REDIS.getHost(), REDIS.getMappedPort(6379));
        redis = new StringRedisTemplate(connections);
    }

    @AfterAll
    static void stopRedis() {
        connections.destroy();
        REDIS.stop();
    }

    @BeforeEach
    void setUp() {
        checker = new SessionChecker(connections, meters);
        redis.opsForHash().put("auth:session:mine", "memberId", "7");
        assertThat(checker.check("mine", 7L)).isEqualTo(Result.ALIVE);
    }

    @AfterEach
    void close() {
        checker.close();
    }

    @Test
    void 없는_세션과_남의_세션은_끝난_것으로_본다() {
        assertThat(checker.check("none", 7L)).isEqualTo(Result.ENDED);
        assertThat(checker.check("mine", 8L)).isEqualTo(Result.ENDED);
        assertThat(skipped()).isZero();
    }

    @Test
    void Redis가_오류로_답하면_건너뛰지_않고_거절한다() {
        redis.opsForValue().set("auth:session:broken", "해시가 아닌 값");

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> checker.check("broken", 7L))
                    .extracting("errorCode").isEqualTo(ErrorCode.TOKEN_STORE_UNAVAILABLE);
        }
        assertThat(checker.check("mine", 7L)).isEqualTo(Result.ALIVE);
    }

    @Test
    void 답이_없으면_잠깐만_기다리고_곧_묻지_않으며_살아나면_다시_확인한다() throws Exception {
        var docker = REDIS.getDockerClient();
        docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        try {
            long start = System.nanoTime();
            for (int i = 0; i < 100; i++) {
                assertThat(checker.check("mine", 7L)).isEqualTo(Result.UNKNOWN);
            }
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
            assertThat(skipped()).isEqualTo(100);
        } finally {
            docker.unpauseContainerCmd(REDIS.getContainerId()).exec();
        }

        long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
        redis.opsForValue().set("auth:session:broken", "해시가 아닌 값");
        while (!refuses("broken") && System.nanoTime() < deadline) {
            Thread.sleep(100);
        }
        // 오류라도 답이 왔으면 닿은 것이다. 곧바로 다시 물어도 건너뛰지 않는다.
        assertThat(refuses("broken")).isTrue();
        assertThat(checker.check("mine", 7L)).isEqualTo(Result.ALIVE);
        assertThat(checker.check("none", 7L)).isEqualTo(Result.ENDED);
    }

    @Test
    void 연결조차_되지_않으면_건너뛴다() {
        LettuceConnectionFactory nowhere = connectionsTo("127.0.0.1", 1);
        SessionChecker disconnected = new SessionChecker(nowhere, meters);
        try {
            assertThat(disconnected.check("mine", 7L)).isEqualTo(Result.UNKNOWN);
        } finally {
            disconnected.close();
            nowhere.destroy();
        }
    }

    private boolean refuses(String sid) {
        try {
            checker.check(sid, 7L);
            return false;
        } catch (BusinessException e) {
            return true;
        }
    }

    private double skipped() {
        return meters.counter("auth.session.check.skipped").count();
    }

    private static LettuceConnectionFactory connectionsTo(String host, int port) {
        LettuceConnectionFactory factory =
                new LettuceConnectionFactory(new RedisStandaloneConfiguration(host, port));
        factory.start();
        return factory;
    }
}
