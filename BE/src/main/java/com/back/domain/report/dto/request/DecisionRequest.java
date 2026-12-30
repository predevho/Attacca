package com.back.domain.report.dto.request;

import com.back.domain.report.entity.DecisionAction;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 관리자의 처리. 화면에서 본 상태를 함께 보내, 보는 사이 바뀌었으면 처리하지 않는다.
 *
 * @param contentVersion 본 내용의 버전
 * @param lastDecisionId 본 마지막 처리. 없었으면 null
 * @param upToReportId 본 마지막 신고. 그 뒤에 온 신고는 닫지 않는다. 처리할 신고가 없었으면 null
 */
public record DecisionRequest(
        @NotNull(message = "처리 방법을 골라 주세요.") DecisionAction action,
        @NotBlank(message = "사유를 적어 주세요.")
        @Size(max = 500, message = "사유는 500자를 넘을 수 없습니다.") String reason,
        @NotNull(message = "본 내용의 버전이 필요합니다.") Integer contentVersion,
        Long lastDecisionId,
        Long upToReportId) {
}
