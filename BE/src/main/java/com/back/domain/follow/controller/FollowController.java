package com.back.domain.follow.controller;

import com.back.domain.follow.dto.FollowCountsResponse;
import com.back.domain.follow.dto.FollowStateResponse;
import com.back.domain.follow.service.FollowService;
import com.back.domain.member.dto.MemberDisplay;
import com.back.global.common.ApiResponse;
import com.back.global.common.CursorPage;
import com.back.global.common.PageRequestPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 팔로우 API. 모두 인증이 필요하다. 목록과 수는 본인 것만 볼 수 있다. */
@RestController
@RequestMapping("/api/v1/members")
@RequiredArgsConstructor
public class FollowController {

    private final FollowService followService;

    @GetMapping("/{memberId}/follow")
    public ApiResponse<FollowStateResponse> state(@AuthenticationPrincipal Long me, @PathVariable Long memberId) {
        return ApiResponse.success(new FollowStateResponse(followService.isFollowing(me, memberId)));
    }

    @PutMapping("/{memberId}/follow")
    public ApiResponse<FollowStateResponse> follow(@AuthenticationPrincipal Long me, @PathVariable Long memberId) {
        followService.follow(me, memberId);
        return ApiResponse.success(new FollowStateResponse(true));
    }

    @DeleteMapping("/{memberId}/follow")
    public ApiResponse<FollowStateResponse> unfollow(@AuthenticationPrincipal Long me, @PathVariable Long memberId) {
        followService.unfollow(me, memberId);
        return ApiResponse.success(new FollowStateResponse(false));
    }

    @GetMapping("/me/following")
    public ApiResponse<CursorPage<MemberDisplay, Long>> following(@AuthenticationPrincipal Long me,
            @RequestParam(required = false) Long cursor, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(followService.getFollowing(me, cursor, PageRequestPolicy.size(size)));
    }

    @GetMapping("/me/followers")
    public ApiResponse<CursorPage<MemberDisplay, Long>> followers(@AuthenticationPrincipal Long me,
            @RequestParam(required = false) Long cursor, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(followService.getFollowers(me, cursor, PageRequestPolicy.size(size)));
    }

    @GetMapping("/me/follow-counts")
    public ApiResponse<FollowCountsResponse> counts(@AuthenticationPrincipal Long me) {
        return ApiResponse.success(followService.getCounts(me));
    }
}
