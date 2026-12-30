package com.back.domain.report.entity;

/** 신고하는 이유. 화면의 문구는 클라이언트가 정한다. */
public enum ReportReason {
    /** 실제로 열리지 않는 공연. */
    FAKE,
    /** 일시나 장소 등이 사실과 다름. */
    WRONG_INFO,
    INAPPROPRIATE,
    /** 광고나 도배. */
    SPAM,
    /** 설명을 반드시 적는다. */
    OTHER
}
