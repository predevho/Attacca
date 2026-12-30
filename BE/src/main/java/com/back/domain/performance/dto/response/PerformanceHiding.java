package com.back.domain.performance.dto.response;

import com.back.domain.performance.entity.Performance;
import java.time.LocalDateTime;

/** 관리자가 숨긴 사유와 시각. 주최자와 관리자만 본다. */
public record PerformanceHiding(String reason, LocalDateTime hiddenAt) {

    /** 숨기지 않은 공연이면 null이다. */
    static PerformanceHiding of(Performance performance) {
        return performance.isHidden()
                ? new PerformanceHiding(performance.getHiddenReason(), performance.getHiddenAt())
                : null;
    }
}
