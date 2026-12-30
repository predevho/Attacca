package com.back.domain.member.dto.request;

import com.back.domain.member.entity.MemberIdentity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 본인 닉네임 부분 수정 요청. 가입 시와 같은 2~20자 규칙을 적용한다. */
public record UpdateNicknameRequest(
        @NotBlank(message = "닉네임을 입력해 주세요.")
        @Size(min = 2, max = 20, message = "닉네임은 2자 이상 20자 이하여야 합니다.")
        String nickname,
        boolean agreedTerms,
        boolean agreedPrivacy) {

    /** 저장할 모양으로 먼저 맞춘다. 그래야 길이 검사가 공백과 풀어쓴 자모를 뺀 실제 글자 수를 센다. */
    public UpdateNicknameRequest {
        nickname = nickname == null ? null : MemberIdentity.nickname(nickname);
    }
}
