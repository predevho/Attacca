package com.back.global.security;

/** 요청을 허용할지 정할 때 필요한 회원의 지금 상태. */
public record MemberAccess(Role role, boolean onboardingComplete) {
}
