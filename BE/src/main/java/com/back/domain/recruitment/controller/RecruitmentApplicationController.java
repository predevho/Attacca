package com.back.domain.recruitment.controller;

import com.back.domain.recruitment.dto.request.CancelApplicationRequest;
import com.back.domain.recruitment.dto.request.ApplyRecruitmentRequest;
import com.back.domain.recruitment.dto.response.RecruitmentApplicationResponse;
import com.back.domain.recruitment.service.RecruitmentApplicationService;
import com.back.global.common.ApiResponse;
import com.back.global.common.TimeCursor;
import com.back.global.common.CursorPage;
import com.back.global.common.PageRequestPolicy;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 구인 공고 지원 API. 모두 인증 필요(principal = memberId).
 * 지원=인증 회원(본인 공고 제외), 지원자 목록·수락·거절=공고 작성자, 철회=지원자 본인.
 */
@RestController
@RequestMapping("/api/v1/recruitments")
@RequiredArgsConstructor
public class RecruitmentApplicationController {

    private final RecruitmentApplicationService applicationService;

    @PostMapping("/{id}/applications")
    public ApiResponse<RecruitmentApplicationResponse> apply(
            @AuthenticationPrincipal Long memberId, @PathVariable Long id,
            @Valid @RequestBody ApplyRecruitmentRequest request) {
        return ApiResponse.success(applicationService.apply(memberId, id, request));
    }

    @GetMapping("/{id}/applications")
    public ApiResponse<CursorPage<RecruitmentApplicationResponse, TimeCursor>> listForPosting(
            @AuthenticationPrincipal Long memberId, @PathVariable Long id,
            @RequestParam(required = false) TimeCursor cursor,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(applicationService.getApplicationsForPosting(memberId, id,
                cursor, PageRequestPolicy.size(size)));
    }

    /** 이 공고에 내가 낸 가장 최근 지원. 없으면 data가 null이다. */
    @GetMapping("/{id}/applications/me")
    public ApiResponse<RecruitmentApplicationResponse> getMine(
            @AuthenticationPrincipal Long memberId, @PathVariable Long id) {
        return ApiResponse.success(applicationService.getMyApplicationForPosting(memberId, id));
    }

    @GetMapping("/applications/me")
    public ApiResponse<CursorPage<RecruitmentApplicationResponse, TimeCursor>> listMine(
            @AuthenticationPrincipal Long memberId,
            @RequestParam(required = false) TimeCursor cursor,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(applicationService.getMyApplications(memberId, cursor,
                PageRequestPolicy.size(size)));
    }

    @PostMapping("/applications/{applicationId}/accept")
    public ApiResponse<RecruitmentApplicationResponse> accept(
            @AuthenticationPrincipal Long memberId, @PathVariable Long applicationId) {
        return ApiResponse.success(applicationService.accept(memberId, applicationId));
    }

    @PostMapping("/applications/{applicationId}/reject")
    public ApiResponse<RecruitmentApplicationResponse> reject(
            @AuthenticationPrincipal Long memberId, @PathVariable Long applicationId) {
        return ApiResponse.success(applicationService.reject(memberId, applicationId));
    }

    @PostMapping("/applications/{applicationId}/withdraw")
    public ApiResponse<RecruitmentApplicationResponse> withdraw(
            @AuthenticationPrincipal Long memberId, @PathVariable Long applicationId) {
        return ApiResponse.success(applicationService.withdraw(memberId, applicationId));
    }

    /** 수락된 지원의 취소. 지원자와 작성자 모두 할 수 있고 사유는 상대에게 보인다. */
    @PostMapping("/applications/{applicationId}/cancel")
    public ApiResponse<RecruitmentApplicationResponse> cancel(
            @AuthenticationPrincipal Long memberId, @PathVariable Long applicationId,
            @Valid @RequestBody CancelApplicationRequest request) {
        return ApiResponse.success(applicationService.cancel(memberId, applicationId, request.reason()));
    }
}
