package com.back.domain.performance.dto.response;

import com.back.domain.performance.entity.Performance;
import java.time.LocalDateTime;

/** 공연을 취소한 사유와 시각. */
public record PerformanceCancellation(String reason, LocalDateTime canceledAt) {

    /** 취소하지 않은 공연이면 null이다. */
    static PerformanceCancellation of(Performance performance) {
        return performance.isCanceled()
                ? new PerformanceCancellation(performance.getCancelReason(), performance.getCanceledAt())
                : null;
    }
}
