package com.back.global.security.jwt;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT 설정값. application.yaml 의 jwt.* 에 바인딩된다.
 * secret 은 환경변수(JWT_SECRET)로 주입하며 저장소에 실제 값을 커밋하지 않는다.
 * refresh의 만료는 로그인 유지 기간({@code SessionProperties})이 정한다.
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(String secret, long accessTokenExpiry) {

    private static final int MIN_SECRET_BYTES = 32;

    /** 값이 없거나 짧으면 기동을 멈춘다. 알려진 기본값으로 켜지면 누구나 토큰을 만들 수 있다. */
    public JwtProperties {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException("JWT_SECRET을 32바이트 이상으로 설정해야 합니다.");
        }
    }
}
