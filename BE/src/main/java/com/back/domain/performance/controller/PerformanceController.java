package com.back.domain.performance.controller;

import com.back.domain.performance.dto.request.CancelPerformanceRequest;
import com.back.domain.performance.dto.request.PerformanceRequest;
import com.back.domain.performance.dto.response.PerformanceResponse;
import com.back.domain.performance.service.PerformanceService;
import com.back.global.common.ApiResponse;
import com.back.global.storage.upload.UploadIdRequest;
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
 * 연주회 API. 모두 인증 필요(principal = memberId).
 * 등록은 회원 누구나 하고, 모더레이션 삭제는 역할로 판정 — 어드민 전용 경로 없음.
 * 목록은 {@link PerformancePublicController}에만 있고 회원도 그것을 쓴다.
 */
@RestController
@RequestMapping("/api/v1/performances")
@RequiredArgsConstructor
public class PerformanceController {

    private final PerformanceService performanceService;

    @PostMapping
    public ApiResponse<PerformanceResponse> register(@AuthenticationPrincipal Long memberId,
            @Valid @RequestBody PerformanceRequest request) {
        return ApiResponse.success(performanceService.register(memberId, request));
    }

    @GetMapping("/{id}")
    public ApiResponse<PerformanceResponse> get(@AuthenticationPrincipal Long memberId,
            Authentication authentication, @PathVariable Long id) {
        return ApiResponse.success(
                performanceService.getPerformance(memberId, AuthorizationRoles.isAdmin(authentication), id));
    }

    @PutMapping("/{id}")
    public ApiResponse<PerformanceResponse> edit(@AuthenticationPrincipal Long memberId,
            @PathVariable Long id, @Valid @RequestBody PerformanceRequest request) {
        return ApiResponse.success(performanceService.editPerformance(memberId, id, request));
    }

    /** 취소. 삭제와 달리 상세 주소로 취소 사유를 계속 보여 준다. */
    @PostMapping("/{id}/cancel")
    public ApiResponse<PerformanceResponse> cancel(@AuthenticationPrincipal Long memberId,
            @PathVariable Long id, @Valid @RequestBody CancelPerformanceRequest request) {
        return ApiResponse.success(performanceService.cancelPerformance(memberId, id, request.reason()));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal Long memberId,
            Authentication authentication, @PathVariable Long id) {
        performanceService.deletePerformance(memberId, AuthorizationRoles.isAdmin(authentication), id);
        return ApiResponse.success();
    }

    @PutMapping("/{id}/poster")
    public ApiResponse<PerformanceResponse> poster(@AuthenticationPrincipal Long memberId,
            @PathVariable Long id, @Valid @RequestBody UploadIdRequest request) {
        return ApiResponse.success(performanceService.updatePoster(memberId, id, request.uploadId()));
    }

}
