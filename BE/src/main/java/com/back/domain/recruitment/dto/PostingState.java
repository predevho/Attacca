package com.back.domain.recruitment.dto;

/** 지원자가 보는 공고의 상태. */
public enum PostingState {
    VISIBLE,
    /** 작성자가 탈퇴를 신청해 잠시 볼 수 없다. */
    HIDDEN,
    /** 작성자가 탈퇴했다. 공고는 볼 수 있지만 기다리는 지원을 처리할 사람이 없다. */
    ABANDONED,
    DELETED
}
