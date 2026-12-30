package com.back.domain.report.entity;

/** 관리자의 처리. */
public enum DecisionAction {
    HIDE,
    /** 숨긴 것을 다시 공개한다. */
    RESTORE,
    /** 문제없음. 들어온 신고만 닫고 공개 여부는 바꾸지 않는다. */
    DISMISS
}
