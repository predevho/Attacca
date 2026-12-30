package com.back.domain.report.dto.response;

import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.report.dto.ReportedContent;
import com.back.domain.report.entity.DecisionAction;
import com.back.domain.report.entity.Report;
import com.back.domain.report.entity.ReportDecision;
import com.back.domain.report.entity.ReportReason;
import com.back.domain.report.entity.ReportTargetType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 관리자가 보는 한 대상의 신고와 처리 이력.
 *
 * @param openCount 처리하지 않은 신고 수. {@code reports}에는 먼저 온 것부터 일부만 담길 수 있다
 */
public record ReportCaseResponse(ReportTargetType targetType, Long targetId, String title, MemberDisplay owner,
        ReportCaseState state, int contentVersion, long openCount, List<Item> reports, List<Decision> decisions) {

    /** {@code changedSince}는 신고한 뒤 내용이 바뀌었는지. */
    public record Item(Long id, MemberDisplay reporter, ReportReason reason, String description,
            boolean changedSince, LocalDateTime createdAt) {
    }

    /** 최근 것부터다. */
    public record Decision(Long id, DecisionAction action, String reason, MemberDisplay decidedBy,
            LocalDateTime createdAt) {
    }

    public static ReportCaseResponse of(ReportTargetType type, ReportedContent content, long openCount,
            List<Report> reports, List<ReportDecision> decisions, Map<Long, MemberDisplay> members) {
        return new ReportCaseResponse(type, content.id(), content.title(), members.get(content.ownerId()),
                ReportCaseState.of(content), content.version(), openCount,
                reports.stream().map(r -> new Item(r.getId(), members.get(r.getReporterId()), r.getReason(),
                        r.getDescription(), r.getContentVersion() != content.version(), r.getCreatedAt())).toList(),
                decisions.stream().map(d -> new Decision(d.getId(), d.getAction(), d.getReason(),
                        members.get(d.getDecidedBy()), d.getCreatedAt())).toList());
    }
}
