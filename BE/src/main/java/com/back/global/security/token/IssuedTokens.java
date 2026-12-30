package com.back.global.security.token;

import java.time.Duration;

/**
 * 발급한 토큰.
 *
 * @param refreshToken 교체하지 않았으면 null. 이때 가지고 있던 refresh를 그대로 쓴다
 * @param refreshExpiresIn refresh가 끝날 때까지 남은 초. 브라우저 시계가 틀려도 맞도록 시각이 아니라 길이로 준다
 */
public record IssuedTokens(String accessToken, String refreshToken, Long refreshExpiresIn) {

    static IssuedTokens accessOnly(String accessToken) {
        return new IssuedTokens(accessToken, null, null);
    }

    static IssuedTokens of(String accessToken, String refreshToken, Duration refreshExpiresIn) {
        return new IssuedTokens(accessToken, refreshToken, refreshExpiresIn.toSeconds());
    }
}
