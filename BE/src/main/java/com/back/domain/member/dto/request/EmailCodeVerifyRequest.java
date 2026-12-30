package com.back.domain.member.dto.request;

import com.back.domain.member.email.EmailPurpose;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** 메일로 받은 코드 확인. */
public record EmailCodeVerifyRequest(
        @NotBlank(message = "이메일을 입력해 주세요.") String email,
        @NotNull(message = "용도가 없습니다.") EmailPurpose purpose,
        @NotNull(message = "코드를 입력해 주세요.")
        @Pattern(regexp = "^[0-9]{6}$", message = "여섯 자리 숫자를 입력해 주세요.") String code) {
}
