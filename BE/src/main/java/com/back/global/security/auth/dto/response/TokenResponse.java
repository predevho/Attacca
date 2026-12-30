package com.back.global.security.auth.dto.response;

import com.back.global.security.token.IssuedTokens;

/** 재발급 결과. refresh를 바꾸지 않았으면 {@code refreshSession}과 {@code refreshExpiresIn}이 null이다. */
public record TokenResponse(String accessToken, String refreshSession, Long refreshExpiresIn) {

    public static TokenResponse from(IssuedTokens tokens) {
        return new TokenResponse(tokens.accessToken(), tokens.refreshToken(), tokens.refreshExpiresIn());
    }
}
