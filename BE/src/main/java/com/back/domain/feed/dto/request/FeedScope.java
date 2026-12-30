package com.back.domain.feed.dto.request;

/** 타임라인에 담을 글의 범위. */
public enum FeedScope {
    ALL,
    /** 내가 팔로우한 회원의 글. 내 글은 들어가지 않는다. */
    FOLLOWING
}
