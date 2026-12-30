package com.back.domain.report.service;

import com.back.domain.member.service.MemberLocks;
import com.back.domain.member.service.MemberQueryService;
import com.back.domain.notification.dto.NewNotification;
import com.back.domain.notification.entity.NotificationType;
import com.back.domain.notification.service.NotificationRecorder;
import com.back.domain.report.dto.OpenReports;
import com.back.domain.report.dto.ReportedContent;
import com.back.domain.report.dto.request.DecisionRequest;
import com.back.domain.report.dto.response.ReportCaseResponse;
import com.back.domain.report.dto.response.ReportCaseSummary;
import com.back.domain.report.entity.DecisionAction;
import com.back.domain.report.entity.Report;
import com.back.domain.report.entity.ReportDecision;
import com.back.domain.report.entity.ReportTargetType;
import com.back.domain.report.repository.ReportDecisionRepository;
import com.back.domain.report.repository.ReportRepository;
import com.back.global.common.CursorPage;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 관리자가 신고를 대상별로 모아 보고 처리한다. */
@Service
@RequiredArgsConstructor
public class ReportDecisionService {

    /** 한 번에 보여 주는 신고와 처리 이력의 수. 신고가 더 많으면 본 것까지만 닫히고 나머지가 이어서 보인다. */
    private static final Limit DETAIL_LIMIT = Limit.of(100);

    private final ReportRepository reports;
    private final ReportDecisionRepository decisions;
    private final ReportTargets targets;
    private final MemberLocks memberLocks;
    private final MemberQueryService memberQueryService;
    private final NotificationRecorder notifications;
    private final Clock clock;

    @Transactional(readOnly = true)
    public long countOpenCases() {
        return reports.countOpenCases();
    }

    /** 처리할 것. 먼저 신고된 것부터다. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CursorPage<ReportCaseSummary, Long> getOpenCases(Long cursor, int size) {
        List<OpenReports> rows = reports.findOpenCases(cursor == null ? 0L : cursor, Limit.of(size + 1));
        return CursorPage.of(rows, size, OpenReports::firstId, page -> summarize(page, OpenReports::targetType,
                OpenReports::targetId, (row, content) -> ReportCaseSummary.of(row.targetType(), content, row.count(),
                        row.firstAt())));
    }

    /** 지금 숨겨져 있는 것. 처리할 신고가 없어도 여기서 찾아 되돌릴 수 있다. 숨긴 뒤 작성자가 지운 것은 뺀다. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CursorPage<ReportCaseSummary, Long> getHiddenCases(Long cursor, int size) {
        long before = cursor == null ? Long.MAX_VALUE : cursor;
        Limit limit = Limit.of(size + 1);
        List<ReportDecision> rows = targets.all().stream()
                .flatMap(target -> decisions.findHiding(target.type(), target.findHiddenIds(), before, limit).stream())
                .sorted(Comparator.comparing(ReportDecision::getId).reversed())
                .limit(size + 1L).toList();
        return CursorPage.of(rows, size, ReportDecision::getId, page -> summarize(page, ReportDecision::getTargetType,
                ReportDecision::getTargetId, (row, content) -> ReportCaseSummary.of(row.getTargetType(), content,
                        countOpen(row.getTargetType(), row.getTargetId()), row.getCreatedAt())));
    }

    private interface ToSummary<R> {
        ReportCaseSummary of(R row, ReportedContent content);
    }

    /** 종류마다 대상을 한 번에 읽는다. */
    private <R> List<ReportCaseSummary> summarize(List<R> rows, Function<R, ReportTargetType> typeOf,
            Function<R, Long> idOf, ToSummary<R> toSummary) {
        Map<ReportTargetType, Map<Long, ReportedContent>> contents = rows.stream()
                .collect(Collectors.groupingBy(typeOf, Collectors.mapping(idOf, Collectors.toSet())))
                .entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
                        entry -> targets.of(entry.getKey()).findAll(entry.getValue())));
        return rows.stream().map(row -> toSummary.of(row, contents.get(typeOf.apply(row)).get(idOf.apply(row)))).toList();
    }

    /**
     * 신고와 내용을 따로 읽으므로 같은 시점으로 읽는다. 여기서 본 상태가 처리할 때의 기준이 된다. 작성자가
     * 관리자여도 자기 것은 볼 수 없다. 누가 신고했는지 알게 되기 때문이다.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReportCaseResponse getCase(Long adminId, ReportTargetType type, Long targetId) {
        ReportedContent content = Optional.ofNullable(targets.of(type).findAll(Set.of(targetId)).get(targetId))
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_TARGET_NOT_FOUND));
        requireNotOwner(adminId, content);
        List<Report> open = reports.findByTargetTypeAndTargetIdAndDecisionIdIsNullOrderById(type, targetId, DETAIL_LIMIT);
        List<ReportDecision> history = decisions.findByTargetTypeAndTargetIdOrderByIdDesc(type, targetId, DETAIL_LIMIT);
        Set<Long> members = new HashSet<>(Set.of(content.ownerId()));
        open.forEach(report -> members.add(report.getReporterId()));
        history.forEach(decision -> members.add(decision.getDecidedBy()));
        return ReportCaseResponse.of(type, content, countOpen(type, targetId), open, history,
                memberQueryService.findDisplaysByIds(members));
    }

    /**
     * 처리한다. 작성자 → 대상 순서로 잠근 뒤, 관리자가 본 내용과 마지막 처리가 그대로인지 확인한다. 달라졌으면
     * 옛 화면을 보고 내린 판단이므로 처리하지 않는다. 본 뒤에 온 신고는 닫지 않고 남긴다.
     */
    @Transactional
    public void decide(Long adminId, ReportTargetType type, Long targetId, DecisionRequest request) {
        ReportTarget target = targets.of(type);
        Long ownerId = Optional.ofNullable(target.findAll(Set.of(targetId)).get(targetId))
                .map(ReportedContent::ownerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_TARGET_NOT_FOUND));
        memberLocks.lock(ownerId);
        ReportedContent content = target.lock(targetId)
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_TARGET_NOT_FOUND));
        requireNotOwner(adminId, content);
        requireUnchanged(type, content, request);

        String reason = request.reason().strip();
        ReportDecision decision = decisions.saveAndFlush(ReportDecision.create(type, targetId, request.action(), reason,
                content.version(), adminId, LocalDateTime.now(clock)));
        if (request.action() == DecisionAction.RESTORE) {
            target.restore(targetId);
            announce(type.getRestored(), content, decision);
            return;
        }
        int closed = !isShown(type, targetId, request.upToReportId()) ? 0
                : reports.close(type, targetId, request.upToReportId(), decision.getId());
        if (closed == 0) {
            throw new BusinessException(ErrorCode.REPORT_CASE_CHANGED);
        }
        if (request.action() == DecisionAction.HIDE) {
            target.hide(targetId, reason);
            announce(type.getHidden(), content, decision);
        }
    }

    private void requireUnchanged(ReportTargetType type, ReportedContent content, DecisionRequest request) {
        boolean possible = switch (request.action()) {
            case HIDE -> content.isPublic();
            case RESTORE -> content.hidden() && !content.deleted();
            case DISMISS -> true;
        };
        Long lastDecisionId = decisions.findLastId(type, content.id()).orElse(null);
        if (!possible || content.version() != request.contentVersion()
                || !Objects.equals(lastDecisionId, request.lastDecisionId())) {
            throw new BusinessException(ErrorCode.REPORT_CASE_CHANGED);
        }
    }

    private void requireNotOwner(Long adminId, ReportedContent content) {
        if (content.ownerId().equals(adminId)) {
            throw new BusinessException(ErrorCode.REPORT_OWN_CASE);
        }
    }

    /** 한 번에 보여 주는 신고 안에 있는가. 화면에 나오지 않은 신고까지 닫지 못하게 한다. */
    private boolean isShown(ReportTargetType type, Long targetId, Long reportId) {
        return reportId != null && reports.findOpenIds(type, targetId, DETAIL_LIMIT).contains(reportId);
    }

    private void announce(NotificationType type, ReportedContent content, ReportDecision decision) {
        notifications.record(new NewNotification(type, content.ownerId(), decision.getId(), content.id(),
                content.title(), decision.getReason()));
    }

    private long countOpen(ReportTargetType type, Long targetId) {
        return reports.countByTargetTypeAndTargetIdAndDecisionIdIsNull(type, targetId);
    }
}
