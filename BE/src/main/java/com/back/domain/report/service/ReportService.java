package com.back.domain.report.service;

import com.back.domain.member.service.MemberLocks;
import com.back.domain.report.dto.ReportReceived;
import com.back.domain.report.dto.ReportedContent;
import com.back.domain.report.dto.request.ReportRequest;
import com.back.domain.report.entity.Report;
import com.back.domain.report.repository.ReportRepository;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 회원의 신고를 받는다. 처리는 {@link ReportDecisionService}가 한다. */
@Service
@RequiredArgsConstructor
public class ReportService {

    private final ReportRepository reports;
    private final ReportTargets targets;
    private final MemberLocks memberLocks;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /**
     * 신고한 회원을 먼저 잠근다. 같은 회원의 신고가 차례로 처리되고, 탈퇴가 지운 설명이 그 뒤에 다시 생기지 않는다.
     * 대상도 잠가 관리자의 처리와 겹치지 않게 한다. 숨기는 중이었으면 없는 것으로 답한다.
     */
    @Transactional
    public void report(Long reporterId, ReportRequest request) {
        memberLocks.lockActive(reporterId);
        ReportedContent content = targets.of(request.targetType()).lock(request.targetId())
                .filter(ReportedContent::isPublic)
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_TARGET_NOT_FOUND));
        if (content.ownerId().equals(reporterId)) {
            throw new BusinessException(ErrorCode.REPORT_OWN_CONTENT);
        }
        if (reports.existsByReporterIdAndTargetTypeAndTargetId(reporterId, request.targetType(), request.targetId())) {
            throw new BusinessException(ErrorCode.ALREADY_REPORTED);
        }
        reports.save(Report.create(reporterId, request.targetType(), request.targetId(), request.reason(),
                request.trimmedDescription(), content.version(), LocalDateTime.now(clock)));
        events.publishEvent(new ReportReceived(request.targetType(), request.targetId()));
    }

    /** 탈퇴가 확정된 회원이 쓴 설명을 지운다. 회원을 잠근 뒤에 부른다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void eraseFor(Long memberId) {
        reports.eraseDescriptions(memberId);
    }
}
