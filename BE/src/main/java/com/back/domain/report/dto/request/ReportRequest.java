package com.back.domain.report.dto.request;

import com.back.domain.report.entity.ReportReason;
import com.back.domain.report.entity.ReportTargetType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReportRequest(
        @NotNull(message = "신고할 대상이 필요합니다.") ReportTargetType targetType,
        @NotNull(message = "신고할 대상이 필요합니다.") Long targetId,
        @NotNull(message = "신고하는 이유를 골라 주세요.") ReportReason reason,
        @Size(max = 500, message = "설명은 500자를 넘을 수 없습니다.") String description) {

    @AssertTrue(message = "어떤 문제인지 설명을 적어 주세요.")
    public boolean isDescribedIfOther() {
        return reason != ReportReason.OTHER || (description != null && !description.isBlank());
    }

    public String trimmedDescription() {
        return description == null || description.isBlank() ? null : description.strip();
    }
}
