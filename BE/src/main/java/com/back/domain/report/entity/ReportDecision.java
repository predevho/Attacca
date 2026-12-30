package com.back.domain.report.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 관리자가 한 대상을 처리한 기록. 고치지 않고 새로 남긴다. */
@Entity
@Table(name = "report_decision")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReportDecision {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportTargetType targetType;

    @Column(nullable = false)
    private Long targetId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DecisionAction action;

    /** 숨김과 되돌림의 사유는 작성자가 본다. */
    @Column(nullable = false, length = 500)
    private String reason;

    /** 관리자가 보고 판단한 내용의 버전. */
    @Column(nullable = false)
    private int contentVersion;

    @Column(nullable = false)
    private Long decidedBy;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public static ReportDecision create(ReportTargetType targetType, Long targetId, DecisionAction action,
            String reason, int contentVersion, Long decidedBy, LocalDateTime now) {
        ReportDecision decision = new ReportDecision();
        decision.targetType = targetType;
        decision.targetId = targetId;
        decision.action = action;
        decision.reason = reason;
        decision.contentVersion = contentVersion;
        decision.decidedBy = decidedBy;
        decision.createdAt = now;
        return decision;
    }
}
