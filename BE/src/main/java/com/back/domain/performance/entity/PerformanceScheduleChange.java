package com.back.domain.performance.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 공연 일정이 바뀌기 전의 일시와 장소. {@link Performance#edit}만 만든다. */
@Entity
@Table(name = "performance_schedule_change")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PerformanceScheduleChange {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "performance_id", nullable = false)
    private Performance performance;

    /** 바뀌기 전의 공연 일시. */
    @Column(nullable = false)
    private LocalDateTime performedAt;

    /** 바뀌기 전의 장소. */
    @Column(nullable = false, length = 200)
    private String venue;

    @Column(nullable = false)
    private LocalDateTime changedAt;

    PerformanceScheduleChange(Performance performance, LocalDateTime changedAt) {
        this.performance = performance;
        this.performedAt = performance.getPerformedAt();
        this.venue = performance.getVenue();
        this.changedAt = changedAt;
    }
}
