package com.back.domain.report.dto;

import com.back.domain.report.entity.ReportTargetType;

/** 신고가 저장됐다. 신고한 회원과 설명은 싣지 않는다. 밖으로 보내는 알림에 쓰기 때문이다. */
public record ReportReceived(ReportTargetType targetType, Long targetId) {
}
