package com.back.domain.member.dto.request;

import com.back.domain.member.email.EmailPurpose;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 이메일로 확인 코드를 보내 달라는 요청. */
public record EmailCodeRequest(
        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "이메일 형식이 올바르지 않습니다.")
        @Size(max = 254, message = "이메일이 너무 깁니다.")
        String email,
        @NotNull(message = "용도가 없습니다.") EmailPurpose purpose) {

    /** 저장할 때처럼 앞뒤 공백을 뺀 값으로 검사한다. */
    public EmailCodeRequest {
        email = email == null ? null : email.strip();
    }
}
