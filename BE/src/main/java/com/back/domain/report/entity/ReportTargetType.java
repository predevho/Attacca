package com.back.domain.report.entity;

import com.back.domain.notification.entity.NotificationType;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 신고할 수 있는 것. 더할 때는 {@code ReportTarget} 구현과 DB의 검사 제약을 함께 더한다. */
@Getter
@RequiredArgsConstructor
public enum ReportTargetType {
    PERFORMANCE("공연", NotificationType.PERFORMANCE_HIDDEN, NotificationType.PERFORMANCE_RESTORED);

    private final String label;
    private final NotificationType hidden;
    private final NotificationType restored;
}
