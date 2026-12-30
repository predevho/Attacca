package com.back.domain.verifiedperformer.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 승인 요청.
 *
 * @param ownershipCode 관리자가 신청자의 계정에서 확인한 코드. 그 사이 새로 발급됐으면 승인하지 않는다
 * @param checkedEvidence 어디에서 무엇을 확인했는지. 신청자에게는 보이지 않는다
 */
public record ApproveRequest(
        @NotBlank(message = "확인한 코드가 필요합니다.") String ownershipCode,
        @NotBlank(message = "무엇을 확인했는지 적어 주세요.")
        @Size(max = 500, message = "확인한 내용은 500자를 넘을 수 없습니다.") String checkedEvidence) {
}
