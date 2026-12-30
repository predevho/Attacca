package com.back.domain.performance.dto.response;

import com.back.domain.member.dto.PublicMemberDisplay;
import com.back.domain.performance.entity.Performance;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 비인증 조회 응답. 필드는 화이트리스트다(DOMAIN-NOTICE-STATUTE §6).
 *
 * <p>주최자는 닉네임·인증 뱃지만 담는다 — 누가 여는 공연인지는 홍보물의 핵심이라 노출하되,
 * 회원 id는 프로필을 비회원에게 공개한 인증 연주자일 때만 나간다({@link PublicMemberDisplay}).
 * 내부 상태({@code updatedAt}·삭제 여부)는 담지 않는다. 취소와 일정 변경은 이미 예매한 사람이 알아야 하므로 담는다.
 */
public record PublicPerformanceResponse(
        Long id,
        PublicMemberDisplay organizer,
        String title,
        String description,
        LocalDateTime performedAt,
        String venue,
        String program,
        String ticketInfo,
        String ticketUrl,
        String posterImageUrl,
        PerformanceCancellation cancellation,
        List<PreviousSchedule> previousSchedules,
        LocalDateTime createdAt) {

    public static PublicPerformanceResponse of(Performance p, PublicMemberDisplay organizer, String posterUrl) {
        return new PublicPerformanceResponse(p.getId(), organizer, p.getTitle(), p.getDescription(),
                p.getPerformedAt(), p.getVenue(), p.getProgram(), p.getTicketInfo(), p.getTicketUrl(), posterUrl,
                PerformanceCancellation.of(p), PreviousSchedule.listOf(p), p.getCreatedAt());
    }
}
