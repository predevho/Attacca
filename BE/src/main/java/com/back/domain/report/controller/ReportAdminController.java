package com.back.domain.report.controller;

import com.back.domain.report.dto.request.DecisionRequest;
import com.back.domain.report.dto.response.OpenCaseCountResponse;
import com.back.domain.report.dto.response.ReportCaseResponse;
import com.back.domain.report.dto.response.ReportCaseSummary;
import com.back.domain.report.entity.ReportTargetType;
import com.back.domain.report.service.ReportDecisionService;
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

/** 신고 처리. {@code /api/v1/admin/**}는 관리자만 부를 수 있다. */
@RestController
@RequestMapping("/api/v1/admin/reports")
@RequiredArgsConstructor
public class ReportAdminController {

    private final ReportDecisionService decisionService;

    @GetMapping("/open")
    public ApiResponse<CursorPage<ReportCaseSummary, Long>> open(@RequestParam(required = false) Long cursor,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(decisionService.getOpenCases(cursor, PageRequestPolicy.size(size)));
    }

    @GetMapping("/open/count")
    public ApiResponse<OpenCaseCountResponse> openCount() {
        return ApiResponse.success(new OpenCaseCountResponse(decisionService.countOpenCases()));
    }

    @GetMapping("/hidden")
    public ApiResponse<CursorPage<ReportCaseSummary, Long>> hidden(@RequestParam(required = false) Long cursor,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(decisionService.getHiddenCases(cursor, PageRequestPolicy.size(size)));
    }

    @GetMapping("/targets/{type}/{targetId}")
    public ApiResponse<ReportCaseResponse> detail(@AuthenticationPrincipal Long adminId,
            @PathVariable ReportTargetType type, @PathVariable Long targetId) {
        return ApiResponse.success(decisionService.getCase(adminId, type, targetId));
    }

    @PostMapping("/targets/{type}/{targetId}/decisions")
    public ApiResponse<ReportCaseResponse> decide(@AuthenticationPrincipal Long adminId,
            @PathVariable ReportTargetType type, @PathVariable Long targetId,
            @Valid @RequestBody DecisionRequest request) {
        decisionService.decide(adminId, type, targetId, request);
        return ApiResponse.success(decisionService.getCase(adminId, type, targetId));
    }
}
