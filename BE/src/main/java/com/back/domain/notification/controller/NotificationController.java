package com.back.domain.notification.controller;

import com.back.domain.notification.dto.request.EmailSettingRequest;
import com.back.domain.notification.dto.request.ReadAllRequest;
import com.back.domain.notification.dto.response.EmailSettingResponse;
import com.back.domain.notification.dto.response.NotificationResponse;
import com.back.domain.notification.dto.response.UnreadCountResponse;
import com.back.domain.notification.entity.EmailTopic;
import com.back.domain.notification.service.NotificationService;
import com.back.global.common.ApiResponse;
import com.back.global.common.CursorPage;
import com.back.global.common.PageRequestPolicy;
import com.back.global.common.TimeCursor;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 내 알림. 모두 로그인해야 하고 자기 것만 다룬다. */
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public ApiResponse<CursorPage<NotificationResponse, TimeCursor>> list(@AuthenticationPrincipal Long memberId,
            @RequestParam(required = false) TimeCursor cursor, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(notificationService.getMine(memberId, cursor, PageRequestPolicy.size(size)));
    }

    @GetMapping("/unread-count")
    public ApiResponse<UnreadCountResponse> unreadCount(@AuthenticationPrincipal Long memberId) {
        return ApiResponse.success(new UnreadCountResponse(notificationService.countUnread(memberId)));
    }

    @PostMapping("/{id}/read")
    public ApiResponse<Void> read(@AuthenticationPrincipal Long memberId, @PathVariable Long id) {
        notificationService.read(memberId, id);
        return ApiResponse.success();
    }

    @PostMapping("/read-all")
    public ApiResponse<Void> readAll(@AuthenticationPrincipal Long memberId, @Valid @RequestBody ReadAllRequest request) {
        notificationService.readUpTo(memberId, request.upToId());
        return ApiResponse.success();
    }

    @GetMapping("/email-settings")
    public ApiResponse<List<EmailSettingResponse>> emailSettings(@AuthenticationPrincipal Long memberId) {
        return ApiResponse.success(notificationService.getEmailSettings(memberId));
    }

    @PutMapping("/email-settings/{topic}")
    public ApiResponse<Void> setEmail(@AuthenticationPrincipal Long memberId, @PathVariable EmailTopic topic,
            @Valid @RequestBody EmailSettingRequest request) {
        notificationService.setEmail(memberId, topic, request.enabled());
        return ApiResponse.success();
    }
}
