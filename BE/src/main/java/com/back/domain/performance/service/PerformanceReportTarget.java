package com.back.domain.performance.service;

import com.back.domain.performance.entity.Performance;
import com.back.domain.performance.repository.PerformanceRepository;
import com.back.domain.report.dto.ReportedContent;
import com.back.domain.report.entity.ReportTargetType;
import com.back.domain.report.service.ReportTarget;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 신고된 공연을 숨기고 되돌린다. */
@Component
@RequiredArgsConstructor
class PerformanceReportTarget implements ReportTarget {

    private final PerformanceRepository performances;

    @Override
    public ReportTargetType type() {
        return ReportTargetType.PERFORMANCE;
    }

    @Override
    public Map<Long, ReportedContent> findAll(Set<Long> ids) {
        return performances.findContents(ids).stream()
                .collect(Collectors.toMap(ReportedContent::id, content -> content));
    }

    @Override
    public Set<Long> findHiddenIds() {
        return performances.findHiddenIds();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<ReportedContent> lock(Long id) {
        return performances.findByIdForUpdate(id).map(PerformanceReportTarget::toContent);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void hide(Long id, String reason) {
        performances.getReferenceById(id).hide(reason);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void restore(Long id) {
        performances.getReferenceById(id).restore();
    }

    private static ReportedContent toContent(Performance p) {
        return new ReportedContent(p.getId(), p.getOrganizerId(), p.getTitle(), p.getContentVersion(), p.isHidden(),
                p.isDeleted());
    }
}
