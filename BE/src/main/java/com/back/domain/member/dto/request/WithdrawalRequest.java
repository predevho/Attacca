package com.back.domain.member.dto.request;

import jakarta.validation.constraints.Pattern;

/** 탈퇴 신청. 비밀번호가 있는 회원은 비밀번호로, 소셜 전용 회원은 이메일로 받은 코드로 본인을 확인한다. */
public record WithdrawalRequest(
        String password,
        @Pattern(regexp = "\\d{6}", message = "여섯 자리 숫자를 입력해 주세요.") String code) {
}
