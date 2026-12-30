package com.back.domain.performance.dto.response;

import com.back.domain.performance.entity.Performance;
import java.time.LocalDateTime;
import java.util.List;

/** 바뀌기 전의 공연 일정. {@code changedAt}은 다음 일정으로 바꾼 시각이다. */
public record PreviousSchedule(LocalDateTime performedAt, String venue, LocalDateTime changedAt) {

    /** 최근에 바뀐 것부터다. */
    static List<PreviousSchedule> listOf(Performance performance) {
        return performance.getScheduleChanges().reversed().stream()
                .map(change -> new PreviousSchedule(change.getPerformedAt(), change.getVenue(), change.getChangedAt()))
                .toList();
    }
}
