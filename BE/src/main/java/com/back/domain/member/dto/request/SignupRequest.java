package com.back.domain.member.dto.request;

import com.back.domain.member.entity.MemberIdentity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 자체 회원가입 요청. 규칙과 근거는 DOMAIN-MEMBER-STATUTE §3.3.
 *
 * <p>비밀번호 확인(재입력)은 화면에서만 다룬다 — 서버가 확인할 것이 없고,
 * 같은 비밀번호를 한 번 더 실어 보낼 이유도 없다.
 */
public record SignupRequest(
        @NotBlank(message = "아이디를 입력해 주세요.")
        @Pattern(regexp = "^[a-z0-9_]{8,20}$",
                message = "아이디는 영문 소문자·숫자·밑줄 8~20자여야 합니다.")
        String loginId,

        // 길이를 기준으로 삼는다. 특수문자를 강제하면 오히려 예측 가능한 변형(Password1!)을
        // 부른다는 것이 NIST 권고다. 서비스 입력 규칙은 아이디와 같은 20자로 제한한다.
        @NotBlank(message = "비밀번호를 입력해 주세요.")
        @Size(min = 8, max = 20, message = "비밀번호는 8자 이상 20자 이하여야 합니다.")
        @Pattern(regexp = "^\\S+$", message = "비밀번호에 공백은 쓸 수 없습니다.")
        String password,

        // 이메일은 받지 않는다. 확인한 이메일은 증표가 알고 있다.
        @NotBlank(message = "이메일을 먼저 확인해 주세요.")
        String emailTicket,

        @NotBlank(message = "닉네임을 입력해 주세요.")
        @Size(min = 2, max = 20, message = "닉네임은 2자 이상 20자 이하여야 합니다.")
        String nickname,

        // 동의는 화면이 아니라 기록이다. 이 두 값이 참일 때만 가입되고,
        // 가입과 같은 트랜잭션에서 이력이 남는다(DOMAIN-MEMBER-STATUTE §3.4).
        // @AssertTrue 를 쓰지 않는 이유: 메시지가 "입력값이 올바르지 않습니다"로 뭉뚱그려져
        // 무엇을 해야 하는지 알 수 없다. 서비스에서 CONSENT_REQUIRED(400-04)로 따로 답한다.
        boolean agreedTerms,
        boolean agreedPrivacy) {

    /** 저장할 모양으로 먼저 맞춘다. 그래야 길이 검사가 공백과 풀어쓴 자모를 뺀 실제 글자 수를 센다. */
    public SignupRequest {
        nickname = nickname == null ? null : MemberIdentity.nickname(nickname);
    }
}
