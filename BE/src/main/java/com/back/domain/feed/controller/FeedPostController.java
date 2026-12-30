package com.back.domain.feed.controller;

import com.back.domain.feed.dto.request.CreatePostRequest;
import com.back.domain.feed.dto.request.FeedScope;
import com.back.domain.feed.dto.request.UpdatePostRequest;
import com.back.domain.feed.dto.response.PostResponse;
import com.back.domain.feed.service.FeedPostService;
import com.back.global.common.ApiResponse;
import com.back.global.common.CursorPage;
import com.back.global.common.PageRequestPolicy;
import com.back.global.security.AuthorizationRoles;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 게시글 API. 모두 인증 필요(principal = memberId). */
@RestController
@RequestMapping("/api/v1/feed/posts")
@RequiredArgsConstructor
public class FeedPostController {

    private final FeedPostService feedPostService;

    @PostMapping
    public ApiResponse<PostResponse> create(@AuthenticationPrincipal Long memberId,
            @Valid @RequestBody CreatePostRequest request) {
        return ApiResponse.success(feedPostService.createPost(memberId, request));
    }

    @GetMapping
    public ApiResponse<CursorPage<PostResponse, Long>> timeline(@AuthenticationPrincipal Long memberId,
            @RequestParam(defaultValue = "ALL") FeedScope scope,
            @RequestParam(required = false) Long cursor,
            @RequestParam(required = false, defaultValue = "20") int size) {
        return ApiResponse.success(feedPostService.getTimeline(memberId, scope, cursor,
                PageRequestPolicy.size(size)));
    }

    @GetMapping("/{id}")
    public ApiResponse<PostResponse> get(@AuthenticationPrincipal Long memberId,
            @PathVariable Long id) {
        return ApiResponse.success(feedPostService.getPost(memberId, id));
    }

    @PutMapping("/{id}")
    public ApiResponse<PostResponse> edit(@AuthenticationPrincipal Long memberId,
            @PathVariable Long id, @Valid @RequestBody UpdatePostRequest request) {
        return ApiResponse.success(feedPostService.editPost(memberId, id, request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal Long memberId,
            Authentication authentication, @PathVariable Long id) {
        feedPostService.deletePost(memberId, AuthorizationRoles.isAdmin(authentication), id);
        return ApiResponse.success();
    }

}
