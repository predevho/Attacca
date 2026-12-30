package com.back.domain.verifiedperformer.controller;

import com.back.domain.verifiedperformer.dto.request.NicknameChangeCreateRequest;
import com.back.domain.verifiedperformer.dto.response.NicknameChangeResponse;
import com.back.domain.verifiedperformer.service.NicknameChangeService;
import com.back.global.common.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 인증 연주자 본인의 닉네임 변경 신청 API. 일반 회원은 {@code PATCH /api/members/me}로 바로 바꾼다. */
@RestController
@RequestMapping("/api/v1/members/me/nickname-change")
@RequiredArgsConstructor
public class NicknameChangeController {

    private final NicknameChangeService nicknameChangeService;

    @PostMapping
    public ApiResponse<NicknameChangeResponse> request(@AuthenticationPrincipal Long memberId,
            @Valid @RequestBody NicknameChangeCreateRequest request) {
        return ApiResponse.success(nicknameChangeService.request(memberId, request));
    }

    /** 내 최근 신청. 신청한 적이 없으면 data는 null. */
    @GetMapping
    public ApiResponse<NicknameChangeResponse> latest(@AuthenticationPrincipal Long memberId) {
        return ApiResponse.success(nicknameChangeService.getMyLatest(memberId));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<NicknameChangeResponse> cancel(@AuthenticationPrincipal Long memberId, @PathVariable Long id) {
        return ApiResponse.success(nicknameChangeService.cancel(memberId, id));
    }
}
