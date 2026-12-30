package com.back.global.security.jwt;

/** API 요청에 실려 온 토큰의 내용. 온보딩 티켓에는 로그인 세션이 없어 {@code sid}가 null이다. */
public record ApiClaims(Long memberId, String sid) {

    public boolean onboardingTicket() {
        return sid == null;
    }
}
