package com.back.domain.verifiedperformer.controller;

import com.back.domain.verifiedperformer.dto.request.DecisionReasonRequest;
import com.back.domain.verifiedperformer.dto.response.NicknameChangeResponse;
import com.back.domain.verifiedperformer.entity.NicknameChangeStatus;
import com.back.domain.verifiedperformer.service.NicknameChangeService;
import com.back.global.common.ApiResponse;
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

/** 닉네임 변경 신청 심사 API. {@code /api/v1/admin/**}는 관리자만 부를 수 있다. */
@RestController
@RequestMapping("/api/v1/admin/nickname-changes")
@RequiredArgsConstructor
public class NicknameChangeAdminController {

    private final NicknameChangeService nicknameChangeService;

    @GetMapping
    public ApiResponse<CursorPage<NicknameChangeResponse, Long>> requests(
            @RequestParam(defaultValue = "PENDING") NicknameChangeStatus status, @RequestParam(required = false) Long cursor,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(nicknameChangeService.getRequests(status, cursor, PageRequestPolicy.size(size)));
    }

    @PostMapping("/{id}/approve")
    public ApiResponse<NicknameChangeResponse> approve(@AuthenticationPrincipal Long adminId, @PathVariable Long id) {
        return ApiResponse.success(nicknameChangeService.approve(id, adminId));
    }

    @PostMapping("/{id}/reject")
    public ApiResponse<NicknameChangeResponse> reject(@AuthenticationPrincipal Long adminId, @PathVariable Long id,
            @Valid @RequestBody DecisionReasonRequest request) {
        return ApiResponse.success(nicknameChangeService.reject(id, adminId, request.reason()));
    }
}
