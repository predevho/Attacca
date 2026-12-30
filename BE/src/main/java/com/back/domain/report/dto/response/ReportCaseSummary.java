package com.back.domain.report.dto.response;

import com.back.domain.report.dto.ReportedContent;
import com.back.domain.report.entity.ReportTargetType;
import java.time.LocalDateTime;

/** 관리자 목록의 한 줄. {@code at}은 처리할 목록에서는 첫 신고, 숨긴 목록에서는 숨긴 시각이다. */
public record ReportCaseSummary(ReportTargetType targetType, Long targetId, String title, ReportCaseState state,
        long openCount, LocalDateTime at) {

    public static ReportCaseSummary of(ReportTargetType type, ReportedContent content, long openCount,
            LocalDateTime at) {
        return new ReportCaseSummary(type, content.id(), content.title(), ReportCaseState.of(content), openCount, at);
    }
}
