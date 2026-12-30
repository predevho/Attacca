package com.back.domain.performance.service;

import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.member.dto.PublicMemberDisplay;
import com.back.domain.member.service.MemberQueryService;
import com.back.domain.performance.dto.request.PerformanceRequest;
import com.back.domain.performance.dto.response.PerformanceResponse;
import com.back.domain.performance.dto.PerformanceScope;
import com.back.domain.performance.dto.response.PublicPerformanceResponse;
import com.back.domain.performance.entity.Performance;
import com.back.domain.performance.repository.PerformanceRepository;
import com.back.global.common.CursorPage;
import com.back.global.common.TimeCursor;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.storage.FileService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 연주회 등록/조회/목록/수정/취소/삭제. 등록은 로그인한 회원 누구나 한다.
 * 주최자 표시정보는 MEMBER 협력(배치)으로 파생한다.
 */
@Service
@RequiredArgsConstructor
public class PerformanceService {

    private final PerformanceRepository performanceRepository;
    private final MemberQueryService memberQueryService;
    private final FileService fileService;

    @Transactional
    public PerformanceResponse register(Long organizerId, PerformanceRequest request) {
        Performance saved = performanceRepository.save(Performance.create(organizerId,
                request.title(), request.description(), request.performedAt(), request.venue(),
                request.program(), request.ticketInfo(), request.ticketUrl()));
        return toResponse(saved);
    }

    /** 숨긴 공연은 주최자와 관리자만 본다. 본문과 이전 일정을 따로 읽으므로 같은 시점으로 읽는다. 그 사이 일정이 바뀌면 앞뒤가 맞지 않는 이력이 나간다. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PerformanceResponse getPerformance(Long viewerId, boolean viewerIsAdmin, Long id) {
        Performance performance = findActive(id);
        if (performance.isHidden() && !viewerIsAdmin && !performance.getOrganizerId().equals(viewerId)) {
            throw new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND);
        }
        return toResponse(performance);
    }

    // --- 공개 조회 (비인증). 인증 응답과 DTO를 분리한다 — DOMAIN-NOTICE-STATUTE §6 ---

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PublicPerformanceResponse getPublicPerformance(Long id) {
        Performance performance = findActive(id);
        if (performance.isHidden()) {
            throw new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND);
        }
        return toPublicResponses(List.of(performance)).getFirst();
    }

    /**
     * 목록은 회원과 비회원이 함께 쓴다. 첫 요청은 지금(달력은 {@code from})부터 읽고, 다음부터는 커서만 따른다.
     * 그래서 이어 읽는 사이 공연이 시작하거나 취소돼도 다른 공연이 빠지거나 겹치지 않는다.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CursorPage<PublicPerformanceResponse, TimeCursor> getPublicPerformances(PerformanceScope scope,
            LocalDateTime from, LocalDateTime to, TimeCursor cursor, int size) {
        if (scope == PerformanceScope.SCHEDULED && (from == null || to == null)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "달력 조회에는 from과 to가 모두 필요합니다.");
        }
        LocalDateTime firstAt = scope == PerformanceScope.SCHEDULED ? from : LocalDateTime.now();
        TimeCursor start = cursor == null ? new TimeCursor(firstAt, 0L) : cursor;
        if (scope == PerformanceScope.SCHEDULED && start.at().isBefore(from)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "다른 기간의 커서입니다.");
        }
        Limit limit = Limit.of(size + 1);
        List<Performance> rows = switch (scope) {
            case UPCOMING -> performanceRepository.findAfter(start, TimeCursor.LATEST.at(), limit);
            case SCHEDULED -> performanceRepository.findAfter(start, to, limit);
            case PAST -> performanceRepository.findBefore(start, limit);
        };
        return CursorPage.of(rows, size, p -> new TimeCursor(p.getPerformedAt(), p.getId()),
                this::toPublicResponses);
    }

    @Transactional
    public PerformanceResponse editPerformance(Long editorId, Long id, PerformanceRequest request) {
        Performance performance = lockEditable(editorId, id);
        performance.edit(request.title(), request.description(), request.performedAt(),
                request.venue(), request.program(), request.ticketInfo(), request.ticketUrl());
        return toResponse(performance);
    }

    /** 취소는 되돌릴 수 없다. 취소한 뒤에는 내용도 바꿀 수 없다. */
    @Transactional
    public PerformanceResponse cancelPerformance(Long organizerId, Long id, String reason) {
        Performance performance = lockEditable(organizerId, id);
        performance.cancel(reason.strip());
        return toResponse(performance);
    }

    @Transactional
    public void deletePerformance(Long requesterId, boolean requesterIsAdmin, Long id) {
        Performance performance = lockActive(id);
        if (!performance.getOrganizerId().equals(requesterId) && !requesterIsAdmin) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        performance.delete();
    }

    @Transactional
    public PerformanceResponse updatePoster(Long organizerId, Long id, Long uploadId) {
        Performance performance = lockEditable(organizerId, id);
        performance.changePoster(fileService.replaceImage(uploadId, organizerId, performance.getPosterImageKey()));
        return toResponse(performance);
    }

    private Performance findActive(Long id) {
        return performanceRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND));
    }

    private Performance lockActive(Long id) {
        return performanceRepository.findActiveByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND));
    }

    /** 주최자가 바꿀 수 있는 공연을 잠근다. */
    private Performance lockEditable(Long editorId, Long id) {
        Performance performance = lockActive(id);
        if (!performance.getOrganizerId().equals(editorId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (performance.isCanceled()) {
            throw new BusinessException(ErrorCode.PERFORMANCE_CANCELED);
        }
        return performance;
    }

    private PerformanceResponse toResponse(Performance performance) {
        MemberDisplay organizer = memberQueryService
                .findDisplaysByIds(Set.of(performance.getOrganizerId()))
                .get(performance.getOrganizerId());
        return PerformanceResponse.of(performance, organizer, posterUrl(performance));
    }

    private List<PublicPerformanceResponse> toPublicResponses(List<Performance> performances) {
        Map<Long, PublicMemberDisplay> organizers = memberQueryService.findPublicDisplaysByIds(
                performances.stream().map(Performance::getOrganizerId).collect(Collectors.toSet()));
        return performances.stream()
                .map(p -> PublicPerformanceResponse.of(p, organizers.get(p.getOrganizerId()), posterUrl(p)))
                .toList();
    }

    private String posterUrl(Performance p) {
        return p.getPosterImageKey() == null ? null : fileService.getUrl(p.getPosterImageKey());
    }
}
