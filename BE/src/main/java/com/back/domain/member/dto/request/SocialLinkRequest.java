package com.back.domain.member.dto.request;

import jakarta.validation.constraints.NotBlank;

/** 소셜 계정을 기존 회원에 연결하는 요청. {@code linkTicket}은 소셜 로그인 응답에서 받는다. */
public record SocialLinkRequest(
        @NotBlank(message = "연결 정보가 없습니다.") String linkTicket,
        @NotBlank(message = "비밀번호를 입력해 주세요.") String password) {
}
