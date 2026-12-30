package com.back.domain.report.controller;

import com.back.domain.report.dto.request.ReportRequest;
import com.back.domain.report.service.ReportService;
import com.back.global.common.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 로그인한 회원의 신고. */
@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @PostMapping
    public ApiResponse<Void> report(@AuthenticationPrincipal Long memberId, @Valid @RequestBody ReportRequest request) {
        reportService.report(memberId, request);
        return ApiResponse.success();
    }
}
