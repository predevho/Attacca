package com.back.global.security.jwt;

/** 소셜 계정을 연결할 회원과, 제공자가 확인해 준 소셜 계정. */
public record SocialLinkClaims(Long memberId, String provider, String providerUserId) {
}
