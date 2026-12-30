package com.back.global.security.jwt;

import com.back.global.exception.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.security.SignatureException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class JwtProviderTest {

    private final JwtProperties props = new JwtProperties("test-secret-key-that-is-long-enough-for-hs256-0123456789", 1800000L);
    private final JwtProvider jwtProvider = new JwtProvider(props, Clock.systemUTC());

    @Test
    void accessToken_roundTrip_carriesSubjectButNotRole() {
        String token = jwtProvider.createAccessToken(1L, "sid", Instant.MAX);

        Claims claims = jwtProvider.parse(token);

        assertThat(claims.getSubject()).isEqualTo("1");
        assertThat(claims.get("role")).as("권한은 요청마다 회원 정보에서 읽는다").isNull();
        assertThat(claims.get("type", String.class)).isEqualTo("access");
    }

    @Test
    void API에는_access와_온보딩_티켓만_쓸_수_있다() {
        assertThat(jwtProvider.parseApi(jwtProvider.createAccessToken(42L, "sid", Instant.MAX)))
                .isEqualTo(new ApiClaims(42L, "sid"));
        assertThat(jwtProvider.parseApi(jwtProvider.createOnboardingTicket(42L)).onboardingTicket()).isTrue();

        assertRejected(jwtProvider.createRefreshToken(42L, "sid", Instant.now(), Instant.now().plusSeconds(60)),
                ErrorCode.UNSUPPORTED_TOKEN);
        assertRejected(jwtProvider.createAccessToken(42L, null, Instant.MAX), ErrorCode.UNSUPPORTED_TOKEN);
        assertRejected("토큰이 아닌 값", ErrorCode.MALFORMED_TOKEN);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "${JWT_SECRET}", "짧은값"})
    void 비밀값이_없거나_짧으면_만들_수_없다(String secret) {
        assertThatThrownBy(() -> new JwtProperties(secret, 1000L)).hasMessageContaining("JWT_SECRET");
    }

    private void assertRejected(String token, ErrorCode expected) {
        assertThatThrownBy(() -> jwtProvider.parseApi(token)).extracting("errorCode").isEqualTo(expected);
    }

    @Test
    void parse_expiredToken_throwsExpired() {
        JwtProperties expiredProps = new JwtProperties(props.secret(), -1000L);
        JwtProvider expiredProvider = new JwtProvider(expiredProps, Clock.systemUTC());
        String token = expiredProvider.createAccessToken(1L, "sid", Instant.MAX);

        assertThatThrownBy(() -> expiredProvider.parse(token))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void parse_tamperedToken_throwsSignature() {
        JwtProvider other = new JwtProvider(new JwtProperties("another-different-secret-key-long-enough-hs256-987654321", 1800000L), Clock.systemUTC());
        String tokenFromOther = other.createAccessToken(1L, "sid", Instant.MAX);

        assertThatThrownBy(() -> jwtProvider.parse(tokenFromOther))
                .isInstanceOf(SignatureException.class);
    }
}
