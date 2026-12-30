package com.back.domain.performance.dto;

/** 공연 목록 조회 범위. 어느 범위에도 삭제하거나 취소한 공연은 없다. */
public enum PerformanceScope {
    /** 아직 시작하지 않은 공연. 가까운 순. */
    UPCOMING,
    /** 이미 시작한 공연. 최근 순. */
    PAST,
    /** 홈 달력용. performedAt이 [from, to) 범위인 공연, 이른 순. from과 to가 필요하다. */
    SCHEDULED
}
