package com.back.domain.verifiedperformer.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 어드민 직접지정 요청. 코드를 올릴 계정이 없는 회원을 다른 방법으로 확인했을 때 쓴다.
 *
 * @param reason 회원에게 보이는 말. 없어도 된다
 * @param checkedEvidence 무엇으로 본인임을 확인했는지. 회원에게는 보이지 않는다
 */
public record GrantRequest(
        @NotNull(message = "회원 id는 필수입니다.") Long memberId,
        @Size(max = 500, message = "사유는 500자를 넘을 수 없습니다.") String reason,
        @NotBlank(message = "무엇을 확인했는지 적어 주세요.")
        @Size(max = 500, message = "확인한 내용은 500자를 넘을 수 없습니다.") String checkedEvidence) {
}
