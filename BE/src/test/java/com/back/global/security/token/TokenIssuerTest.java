package com.back.global.security.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.security.MemberAccess;
import com.back.global.security.Role;
import com.back.global.security.jwt.JwtProvider;
import com.back.global.security.jwt.JwtProperties;
import com.back.global.security.session.SessionProperties;
import com.back.global.security.session.SessionStore;
import io.jsonwebtoken.Claims;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/** 로그인 세션과 refresh 교체. 판정은 Lua가 하므로 진짜 Redis에서 확인한다. */
@SpringBootTest
@ActiveProfiles("test")
class TokenIssuerTest {

    private static final String CHROME = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36";
    /** 테스트끼리 회원이 겹치지 않게 한다. */
    private static final AtomicLong NEXT_MEMBER = new AtomicLong(1_000_000);

    @Autowired SessionStore store;
    @Autowired SessionProperties sessionProperties;
    @Autowired JwtProperties jwtProperties;
    @Autowired StringRedisTemplate redis;
    @Autowired TransactionTemplate transaction;

    private Instant now;
    private Optional<MemberAccess> member;
    private JwtProvider jwt;
    private TokenIssuer issuer;
    private Long memberId;

    @BeforeEach
    void setUp() {
        now = Instant.now();
        member = Optional.of(new MemberAccess(Role.USER, true));
        Clock clock = new Clock() {
            @Override public Instant instant() { return now; }
            @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        };
        jwt = new JwtProvider(jwtProperties, clock);
        issuer = new TokenIssuer(jwt, store, sessionProperties, id -> member, clock);
        memberId = NEXT_MEMBER.incrementAndGet();
    }

    @Test
    void 재발급하면_두_토큰이_모두_바뀌고_같은_기기로_남는다() {
        IssuedTokens login = login();

        IssuedTokens next = issuer.reissue(login.refreshToken());

        assertThat(next.refreshToken()).isNotBlank().isNotEqualTo(login.refreshToken());
        assertThat(sid(next)).isEqualTo(sid(login));
        assertThat(issuer.reissue(next.refreshToken()).refreshToken()).isNotBlank();
    }

    @Test
    void refresh_원문은_저장하지_않고_기기는_이름만_남긴다() {
        IssuedTokens login = login();

        assertThat(redis.opsForHash().entries(key(login)).values().toString())
                .contains("Windows · Chrome", "WEB").doesNotContain(login.refreshToken(), "Mozilla");
    }

    @Test
    void 쓸_때마다_7일씩_늘지만_로그인한_때부터_14일을_넘지_못한다() {
        IssuedTokens tokens = login();
        assertThat(tokens.refreshExpiresIn()).isEqualTo(Duration.ofDays(7).toSeconds());

        now = now.plus(Duration.ofDays(6));
        tokens = issuer.reissue(tokens.refreshToken());
        assertThat(tokens.refreshExpiresIn()).isEqualTo(Duration.ofDays(7).toSeconds());

        now = now.plus(Duration.ofDays(6));
        tokens = issuer.reissue(tokens.refreshToken());
        assertThat(tokens.refreshExpiresIn()).isEqualTo(Duration.ofDays(2).toSeconds());
        assertThat(redis.getExpire(key(tokens))).as("Redis와 JWT가 같은 때 끝난다")
                .isBetween(Duration.ofDays(14).toSeconds() - 60, Duration.ofDays(14).toSeconds());

        now = now.plus(Duration.ofDays(2)).minusSeconds(60);
        tokens = issuer.reissue(tokens.refreshToken());
        assertThat(Duration.between(now, expiration(tokens.accessToken())))
                .as("access도 세션보다 오래 살지 않는다").isLessThanOrEqualTo(Duration.ofSeconds(61));

        now = now.plusSeconds(120);
        assertRejected(tokens.refreshToken());
    }

    @Test
    void 같은_토큰으로_동시에_재발급하면_한_번만_바뀌고_모두_access를_받는다() throws Exception {
        IssuedTokens login = login();
        int requests = 8;

        List<IssuedTokens> results = together(requests, () -> issuer.reissue(login.refreshToken()));

        assertThat(results).allSatisfy(result -> assertThat(result.accessToken()).isNotBlank());
        assertThat(results).filteredOn(result -> result.refreshToken() != null).hasSize(1);
    }

    @Test
    void 직전_토큰은_30초까지만_받고_다시_내도_시간이_늘지_않는다() {
        IssuedTokens login = login();
        IssuedTokens next = issuer.reissue(login.refreshToken());

        rotatedAgo(next, Duration.ofSeconds(28));
        String rotatedAt = (String) redis.opsForHash().get(key(next), "rotatedAt");
        assertThat(issuer.reissue(login.refreshToken()).refreshToken()).isNull();
        assertThat(redis.opsForHash().get(key(next), "rotatedAt")).isEqualTo(rotatedAt);

        rotatedAgo(next, Duration.ofSeconds(31));
        assertRejected(login.refreshToken());
    }

    @Test
    void 옛_토큰이_다시_오면_그_기기만_로그아웃된다() {
        IssuedTokens stolen = login();
        IssuedTokens otherDevice = login();
        IssuedTokens second = issuer.reissue(stolen.refreshToken());
        IssuedTokens third = issuer.reissue(second.refreshToken());

        assertRejected(stolen.refreshToken()); // 두 번 전 토큰. 30초 안이어도 받지 않는다

        assertRejected(third.refreshToken());
        assertThat(issuer.reissue(otherDevice.refreshToken()).refreshToken()).isNotBlank();
    }

    @Test
    void 믿을_수_없는_토큰은_거절하되_세션은_그대로_둔다() {
        IssuedTokens login = login();
        String sid = sid(login);
        Instant loggedInAt = jwt.parseRefresh(login.refreshToken()).loggedInAt();
        JwtProvider forged = new JwtProvider(
                new JwtProperties("another-secret-key-long-enough-for-hs256-9876543210", 1000L), Clock.systemUTC());

        assertRejected(null);
        assertRejected("예전 형식의 값");
        assertRejected(login.accessToken());
        assertRejected(jwt.createOnboardingTicket(memberId));
        assertRejected(forged.createRefreshToken(memberId, sid, loggedInAt, now.plusSeconds(60)));
        assertRejected(jwt.createRefreshToken(memberId, sid, loggedInAt, now.minusSeconds(1)));
        assertRejected(jwt.createRefreshToken(memberId + 1, sid, loggedInAt, now.plusSeconds(60)));
        assertRejected(jwt.createRefreshToken(memberId, sid, loggedInAt.minusSeconds(5), now.plusSeconds(60)));

        assertThat(issuer.reissue(login.refreshToken()).refreshToken()).isNotBlank();
    }

    @Test
    void 탈퇴한_회원은_재발급하지_않는다() {
        IssuedTokens login = login();

        member = Optional.empty();

        assertRejected(login.refreshToken());
    }

    @Test
    void 로그인_유지_기간을_늘려_배포해도_회원의_세션_목록이_먼저_사라지지_않는다() {
        IssuedTokens login = login();
        SessionProperties longer = new SessionProperties(
                new SessionProperties.Lifetime(Duration.ofDays(30), Duration.ofDays(60)));

        new TokenIssuer(jwt, store, longer, id -> member, Clock.systemUTC()).reissue(login.refreshToken());

        assertThat(redis.getExpire("auth:session:member:" + memberId))
                .isGreaterThanOrEqualTo(redis.getExpire(key(login)));
    }

    @Test
    void 저장이_되돌려지면_로그인_세션도_남지_않는다() {
        IssuedTokens[] tokens = new IssuedTokens[1];

        transaction.executeWithoutResult(status -> {
            tokens[0] = login();
            status.setRollbackOnly();
        });

        assertThat(redis.hasKey(key(tokens[0]))).isFalse();
    }

    @Test
    void 로그아웃은_그_기기만_끝내고_여러_번_해도_된다() {
        IssuedTokens mine = login();
        IssuedTokens other = login();

        issuer.logout(mine.refreshToken());
        issuer.logout(mine.refreshToken());
        issuer.logout("예전 형식의 값");
        issuer.logout(null);

        assertRejected(mine.refreshToken());
        assertThat(issuer.reissue(other.refreshToken()).refreshToken()).isNotBlank();
    }

    @Test
    void 다른_회원의_세션은_지울_수_없다() {
        IssuedTokens login = login();

        store.revoke(sid(login), memberId + 1);

        assertThat(issuer.reissue(login.refreshToken()).refreshToken()).isNotBlank();
    }

    @Test
    void 모든_기기_로그아웃과_재발급이_겹쳐도_살아남는_세션이_없다() throws Exception {
        List<IssuedTokens> devices = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            devices.add(login());
        }
        List<Callable<Object>> tasks = new ArrayList<>();
        devices.forEach(device -> tasks.add(() -> {
            try {
                return issuer.reissue(device.refreshToken());
            } catch (BusinessException e) {
                return e; // 먼저 지워졌다
            }
        }));
        tasks.add(() -> {
            store.revokeAll(memberId);
            return "all";
        });

        together(tasks);

        assertThat(devices).allSatisfy(device -> assertThat(redis.hasKey(key(device))).isFalse());
    }

    @Test
    void 회원의_세션_목록은_가장_늦게_끝나는_세션보다_먼저_사라지지_않는다() {
        String list = "auth:session:member:" + memberId;
        login();
        long whole = redis.getExpire(list);
        assertThat(whole).isGreaterThan(Duration.ofDays(13).toSeconds());

        now = now.minus(Duration.ofDays(3)); // 시계가 느린 서버에서 로그인해도 줄지 않는다
        login();

        assertThat(redis.getExpire(list)).isBetween(whole - 5, whole);
    }

    @Test
    void 저장소에_닿지_못하면_로그인과_재발급을_503으로_거절한다() {
        String refresh = login().refreshToken();
        LettuceConnectionFactory nowhere = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration("127.0.0.1", 1),
                LettuceClientConfiguration.builder().commandTimeout(Duration.ofMillis(500)).build());
        nowhere.start();
        try {
            TokenIssuer broken = new TokenIssuer(jwt, new SessionStore(new StringRedisTemplate(nowhere)),
                    sessionProperties, id -> member, Clock.systemUTC());

            for (Callable<?> call : List.<Callable<?>>of(() -> broken.issue(memberId, null),
                    () -> broken.reissue(refresh), () -> {
                        broken.logout(refresh);
                        return null;
                    })) {
                assertThatThrownBy(call::call).extracting("errorCode")
                        .isEqualTo(ErrorCode.TOKEN_STORE_UNAVAILABLE);
            }
        } finally {
            nowhere.destroy();
        }
    }

    private IssuedTokens login() {
        return issuer.issue(memberId, CHROME);
    }

    private void assertRejected(String refreshToken) {
        assertThatThrownBy(() -> issuer.reissue(refreshToken))
                .extracting("errorCode").isEqualTo(ErrorCode.REVOKED_TOKEN);
    }

    private String sid(IssuedTokens tokens) {
        return jwt.parse(tokens.accessToken()).get("sid", String.class);
    }

    private String key(IssuedTokens tokens) {
        return "auth:session:" + sid(tokens);
    }

    private Instant expiration(String token) {
        Claims claims = jwt.parse(token);
        return claims.getExpiration().toInstant();
    }

    /** 유예는 Redis 시계로 재므로, 기다리는 대신 교체한 시각을 과거로 옮긴다. */
    private void rotatedAgo(IssuedTokens tokens, Duration ago) {
        redis.opsForHash().put(key(tokens), "rotatedAt",
                Long.toString(Instant.now().minus(ago).toEpochMilli()));
    }

    private static <T> List<T> together(int count, Callable<T> task) throws Exception {
        return together(java.util.Collections.nCopies(count, task));
    }

    private static <T> List<T> together(List<? extends Callable<T>> tasks) throws Exception {
        CyclicBarrier start = new CyclicBarrier(tasks.size());
        try (ExecutorService executor = Executors.newFixedThreadPool(tasks.size())) {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }
}
