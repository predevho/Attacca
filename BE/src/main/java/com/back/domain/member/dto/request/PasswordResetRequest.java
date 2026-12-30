package com.back.domain.member.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 비밀번호 재설정. 새 비밀번호의 규칙은 가입({@link SignupRequest})과 같다. */
public record PasswordResetRequest(
        @NotBlank(message = "이메일을 먼저 확인해 주세요.") String emailTicket,

        @NotBlank(message = "새 비밀번호를 입력해 주세요.")
        @Size(min = 8, max = 20, message = "비밀번호는 8자 이상 20자 이하여야 합니다.")
        @Pattern(regexp = "^\\S+$", message = "비밀번호에 공백은 쓸 수 없습니다.")
        String newPassword) {
}
