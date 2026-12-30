package com.back.domain.recruitment.controller;

import com.back.domain.recruitment.dto.request.RecruitmentPostingRequest;
import com.back.domain.recruitment.dto.response.RecruitmentPostingResponse;
import com.back.domain.recruitment.service.RecruitmentPostingService;
import com.back.global.common.ApiResponse;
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
import org.springframework.web.bind.annotation.RestController;

/**
 * 구인 공고 API. 모두 인증 필요(principal = memberId). 목록은 회원도 {@link RecruitmentPublicController}에서 읽는다.
 * 등록은 인증 회원 누구나, 모더레이션 삭제는 역할로 판정 — 어드민 전용 경로 없음.
 */
@RestController
@RequestMapping("/api/v1/recruitments")
@RequiredArgsConstructor
public class RecruitmentPostingController {

    private final RecruitmentPostingService postingService;

    @PostMapping
    public ApiResponse<RecruitmentPostingResponse> register(@AuthenticationPrincipal Long memberId,
            @Valid @RequestBody RecruitmentPostingRequest request) {
        return ApiResponse.success(postingService.register(memberId, request));
    }

    @GetMapping("/{id}")
    public ApiResponse<RecruitmentPostingResponse> get(@PathVariable Long id) {
        return ApiResponse.success(postingService.getPosting(id));
    }

    @PutMapping("/{id}")
    public ApiResponse<RecruitmentPostingResponse> edit(@AuthenticationPrincipal Long memberId,
            @PathVariable Long id, @Valid @RequestBody RecruitmentPostingRequest request) {
        return ApiResponse.success(postingService.editPosting(memberId, id, request));
    }

    @PostMapping("/{id}/close")
    public ApiResponse<RecruitmentPostingResponse> close(@AuthenticationPrincipal Long memberId,
            @PathVariable Long id) {
        return ApiResponse.success(postingService.closePosting(memberId, id));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal Long memberId,
            Authentication authentication, @PathVariable Long id) {
        postingService.deletePosting(memberId, AuthorizationRoles.isAdmin(authentication), id);
        return ApiResponse.success();
    }

}
