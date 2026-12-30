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

/** 회원의 신고 한 건. 한 회원은 같은 대상을 한 번만 신고한다. */
@Entity
@Table(name = "report")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Report {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long reporterId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportTargetType targetType;

    @Column(nullable = false)
    private Long targetId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportReason reason;

    @Column(length = 500)
    private String description;

    /** 신고할 때의 내용 버전. 그 뒤 내용이 바뀌었는지 관리자가 알 수 있다. */
    @Column(nullable = false)
    private int contentVersion;

    /** 이 신고를 닫은 처리. 아직 처리하지 않았으면 null이다. */
    private Long decisionId;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public static Report create(Long reporterId, ReportTargetType targetType, Long targetId, ReportReason reason,
            String description, int contentVersion, LocalDateTime now) {
        Report report = new Report();
        report.reporterId = reporterId;
        report.targetType = targetType;
        report.targetId = targetId;
        report.reason = reason;
        report.description = description;
        report.contentVersion = contentVersion;
        report.createdAt = now;
        return report;
    }
}
