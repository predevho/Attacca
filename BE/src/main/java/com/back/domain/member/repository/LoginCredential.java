package com.back.domain.member.repository;

/** 비밀번호를 확인하기 전에 읽는 최소한의 값. {@code password}는 해시이고 소셜 전용 회원이면 null이다. */
public record LoginCredential(Long memberId, String password) {
}
