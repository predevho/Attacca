package com.back.domain.verifiedperformer.dto.request;

import com.back.domain.member.entity.MemberIdentity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 인증 연주자의 닉네임 변경 신청. 가입할 때와 같은 2~20자 규칙을 적용한다. */
public record NicknameChangeCreateRequest(
        @NotBlank(message = "닉네임을 입력해 주세요.")
        @Size(min = 2, max = 20, message = "닉네임은 2자 이상 20자 이하여야 합니다.")
        String nickname) {

    /** 저장할 모양으로 먼저 맞춘다. 그래야 길이 검사가 실제 글자 수를 센다. */
    public NicknameChangeCreateRequest {
        nickname = nickname == null ? null : MemberIdentity.nickname(nickname);
    }
}
