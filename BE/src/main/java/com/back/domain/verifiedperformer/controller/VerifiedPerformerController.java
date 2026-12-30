package com.back.domain.verifiedperformer.controller;

import com.back.domain.verifiedperformer.dto.response.ApplicationResponse;
import com.back.domain.verifiedperformer.dto.request.ApplyRequest;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import com.back.global.common.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원용 인증 연주자 신청 API. 모두 인증 필요 — principal 은 JWT 의 회원 id(Long).
 * 심사(승인/거절/철회/직접지정)는 어드민 API({@code /api/v1/admin/verified-performers/**})에 있다.
 */
@RestController
@RequestMapping("/api/v1/verified-performers")
@RequiredArgsConstructor
public class VerifiedPerformerController {

    private final VerifiedPerformerService verifiedPerformerService;

    @PostMapping("/applications")
    public ApiResponse<ApplicationResponse> apply(@AuthenticationPrincipal Long memberId,
            @Valid @RequestBody ApplyRequest request) {
        return ApiResponse.success(verifiedPerformerService.apply(memberId, request));
    }

    /** 기한이 지난 계정 확인 코드를 새로 받는다. */
    @PostMapping("/applications/{id}/ownership-code")
    public ApiResponse<ApplicationResponse> renewOwnershipCode(@AuthenticationPrincipal Long memberId,
            @PathVariable Long id) {
        return ApiResponse.success(verifiedPerformerService.renewOwnershipCode(memberId, id));
    }

    /** 관리자가 직접 지정한 회원이 프로필 공개에 동의한다. */
    @PostMapping("/applications/{id}/public-profile-consent")
    public ApiResponse<ApplicationResponse> agreeToPublicProfile(@AuthenticationPrincipal Long memberId,
            @PathVariable Long id) {
        return ApiResponse.success(verifiedPerformerService.agreeToPublicProfile(memberId, id));
    }

    /** 내 최신 신청 상태. 신청 이력이 없으면 data 는 null. */
    @GetMapping("/applications/me")
    public ApiResponse<ApplicationResponse> myLatestApplication(@AuthenticationPrincipal Long memberId) {
        return ApiResponse.success(verifiedPerformerService.getMyLatestApplication(memberId));
    }
}
