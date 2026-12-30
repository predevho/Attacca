package com.back.global.security.jwt;

import java.time.Instant;

/** 서명과 종류를 확인한 refresh의 내용. */
public record RefreshClaims(Long memberId, String sid, Instant loggedInAt) {
}
