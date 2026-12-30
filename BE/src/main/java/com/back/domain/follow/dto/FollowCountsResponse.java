package com.back.domain.follow.dto;

/** 내가 팔로우한 회원 수와 나를 팔로우한 회원 수. */
public record FollowCountsResponse(long following, long followers) {
}
