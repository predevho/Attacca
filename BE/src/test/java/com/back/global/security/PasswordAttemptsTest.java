package com.back.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.data.redis.DataRedisTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

@DataRedisTest
@Import(PasswordAttempts.class)
class PasswordAttemptsTest {

    @Autowired PasswordAttempts attempts;
    @Autowired StringRedisTemplate redis;

    private final String target = "login:" + UUID.randomUUID();

    @Test
    void 한꺼번에_보내도_열_번까지만_확인하게_한다() throws Exception {
        try (ExecutorService executor = Executors.newFixedThreadPool(20)) {
            List<Future<Boolean>> results = IntStream.range(0, 50)
                    .mapToObj(i -> executor.submit(this::allowed)).toList();
            int allowed = 0;
            for (Future<Boolean> result : results) {
                allowed += result.get() ? 1 : 0;
            }
            assertThat(allowed).isEqualTo(10);
        }
    }

    @Test
    void 막는_시간은_첫_시도부터_세고_계속_시도해도_늘지_않는다() {
        wrong(target);
        redis.expire(key(), Duration.ofSeconds(90));
        for (int i = 0; i < 9; i++) {
            wrong(target);
        }

        assertThatThrownBy(() -> wrong(target)).hasMessageContaining("2분 뒤에")
                .extracting("errorCode").isEqualTo(ErrorCode.TOO_MANY_PASSWORD_ATTEMPTS);
        assertThat(redis.getExpire(key())).isBetween(80L, 90L);
    }

    @Test
    void 대상마다_따로_세고_원래_값을_남기지_않는다() {
        for (int i = 0; i < 11; i++) {
            allowed();
        }

        wrong(target + "-other");

        assertThat(redis.keys("*" + target + "*")).isEmpty();
        assertThat(redis.getExpire(key())).isPositive();
    }

    @Test
    void 확인하다_오류가_나면_틀린_것으로_세지_않는다() {
        for (int i = 0; i < 20; i++) {
            assertThatThrownBy(() -> attempts.check(target, () -> {
                throw new IllegalStateException("DB 장애");
            })).isInstanceOf(IllegalStateException.class);
        }
        assertThat(allowed()).isTrue();

        // 확인하는 사이 횟수가 지워지고 새로 틀렸으면 그 횟수는 그대로 둔다.
        assertThatThrownBy(() -> attempts.check(target, () -> {
            attempts.clear(target);
            try {
                Thread.sleep(5);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            wrong(target);
            throw new IllegalStateException("DB 장애");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(redis.opsForValue().get(key())).isEqualTo("1");

        // 확인하는 사이 키가 만료돼도 만료 없는 키를 만들지 않는다.
        assertThatThrownBy(() -> attempts.check(target, () -> {
            redis.delete(key());
            throw new IllegalStateException("DB 장애");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(redis.hasKey(key())).isFalse();
    }

    private void wrong(String to) {
        assertThat(attempts.check(to, Optional::empty)).isEmpty();
    }

    private boolean allowed() {
        try {
            wrong(target);
            return true;
        } catch (BusinessException e) {
            return false;
        }
    }

    private String key() {
        return "auth:password:attempts:" + Sha256.hex(target);
    }
}
