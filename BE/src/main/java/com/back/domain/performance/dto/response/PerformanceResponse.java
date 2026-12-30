package com.back.domain.performance.dto.response;

import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.performance.entity.Performance;
import java.time.LocalDateTime;
import java.util.List;

/** 회원에게 보이는 공연. {@code cancellation}은 취소하지 않았으면, {@code hiding}은 숨기지 않았으면 null이다. */
public record PerformanceResponse(
        Long id,
        MemberDisplay organizer,
        String title,
        String description,
        LocalDateTime performedAt,
        String venue,
        String program,
        String ticketInfo,
        String ticketUrl,
        String posterImageUrl,
        PerformanceCancellation cancellation,
        PerformanceHiding hiding,
        List<PreviousSchedule> previousSchedules,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static PerformanceResponse of(Performance p, MemberDisplay organizer, String posterUrl) {
        return new PerformanceResponse(p.getId(), organizer, p.getTitle(), p.getDescription(), p.getPerformedAt(),
                p.getVenue(), p.getProgram(), p.getTicketInfo(), p.getTicketUrl(), posterUrl,
                PerformanceCancellation.of(p), PerformanceHiding.of(p), PreviousSchedule.listOf(p), p.getCreatedAt(), p.getUpdatedAt());
    }
}
