package com.back.domain.report.dto;

import com.back.domain.report.entity.ReportTargetType;
import java.time.LocalDateTime;

/** 한 대상에 쌓인 처리하지 않은 신고. {@code firstId}는 그중 가장 먼저 온 신고다. */
public record OpenReports(ReportTargetType targetType, Long targetId, Long firstId, long count,
        LocalDateTime firstAt) {
}
