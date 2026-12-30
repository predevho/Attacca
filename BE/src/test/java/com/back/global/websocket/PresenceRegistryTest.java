package com.back.global.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import com.back.support.TestRedis;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/** 두 서버가 같은 Redis를 보고 접속 상태를 정한다. */
class PresenceRegistryTest {

    private static final StringRedisTemplate REDIS = TestRedis.template();
    private static final Clock NOW = Clock.systemUTC();

    private final PresenceRegistry blue = new PresenceRegistry(REDIS, NOW);
    private final PresenceRegistry green = new PresenceRegistry(REDIS, NOW);

    private static PresenceRegistry later(Duration after) {
        return new PresenceRegistry(REDIS, Clock.offset(NOW, after));
    }

    @BeforeEach
    void setUp() {
        REDIS.delete(Set.of("chat:presence:1", "chat:presence:2", "chat:presence:3"));
    }

    @Test
    void 다른_서버의_탭까지_모두_닫아야_오프라인이_된다() {
        blue.connected(1L, "a");
        green.connected(1L, "b");

        assertThat(blue.disconnected(1L, "a")).isTrue();
        assertThat(blue.isOnline(1L)).isTrue();

        assertThat(green.disconnected(1L, "b")).isTrue();
        assertThat(blue.isOnline(1L)).isFalse();
    }

    @Test
    void 세지_않은_연결이나_이미_뺀_연결은_다른_탭의_몫을_빼지_않는다() {
        blue.connected(1L, "a");
        blue.connected(1L, "b");
        blue.disconnected(1L, "b");

        assertThat(blue.disconnected(1L, "b")).isFalse();
        assertThat(blue.disconnected(1L, "never")).isFalse();
        assertThat(blue.disconnected(2L, "a")).isFalse();
        assertThat(blue.isOnline(1L)).isTrue();
    }

    @Test
    void 여러_회원_중_접속한_회원만_돌려준다() {
        blue.connected(1L, "a");
        green.connected(3L, "b");

        assertThat(blue.onlineAmong(Set.of(1L, 2L, 3L))).containsExactlyInAnyOrder(1L, 3L);
        assertThat(blue.onlineAmong(Set.of())).isEmpty();
    }

    @Test
    void 서버가_갑자기_꺼지면_90초_뒤에_오프라인이_되고_살아_있는_서버의_연결은_남는다() {
        blue.connected(1L, "꺼진 서버");
        blue.connected(2L, "꺼진 서버2");
        green.connected(2L, "산 서버");
        later(Duration.ofSeconds(60)).keepAlive(Map.of("산 서버", 2L));

        assertThat(later(Duration.ofSeconds(89)).onlineAmong(Set.of(1L, 2L))).containsExactlyInAnyOrder(1L, 2L);
        assertThat(later(Duration.ofSeconds(91)).onlineAmong(Set.of(1L, 2L))).containsExactly(2L);
    }

    @Test
    void 만료된_연결은_쌓이지_않고_아무도_없으면_키가_저절로_사라진다() {
        blue.connected(1L, "old");
        later(Duration.ofSeconds(91)).connected(1L, "new");

        assertThat(REDIS.opsForZSet().range("chat:presence:1", 0, -1)).containsExactly("new");
        assertThat(REDIS.getExpire("chat:presence:1")).isBetween(80L, 90L);
    }

    @Test
    void Redis에_닿지_못하면_오류_없이_오프라인으로_본다() {
        LettuceConnectionFactory nowhere = new LettuceConnectionFactory("localhost", 1);
        nowhere.afterPropertiesSet();
        nowhere.start();
        PresenceRegistry broken = new PresenceRegistry(new StringRedisTemplate(nowhere), NOW);

        broken.connected(1L, "a");
        assertThat(broken.isOnline(1L)).isFalse();
        assertThat(broken.disconnected(1L, "a")).isFalse();
        nowhere.destroy();
    }
}
