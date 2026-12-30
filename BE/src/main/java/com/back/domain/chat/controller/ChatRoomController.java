package com.back.domain.chat.controller;

import com.back.domain.chat.dto.response.ChatMessageResponse;
import com.back.domain.chat.dto.response.ChatInvitationResponse;
import com.back.domain.chat.dto.response.ChatRequestCountResponse;
import com.back.domain.chat.dto.response.ChatRoomResponse;
import com.back.domain.chat.dto.response.ChatRoomSummaryResponse;
import com.back.domain.chat.dto.request.CreateRoomRequest;
import com.back.domain.chat.dto.request.InviteRequest;
import com.back.domain.chat.dto.request.ReadRequest;
import com.back.domain.chat.dto.request.SendMessageRequest;
import com.back.domain.chat.service.ChatMessageService;
import com.back.domain.chat.service.ChatRoomService;
import com.back.domain.chat.service.DirectRoomService;
import com.back.domain.chat.service.GroupInvitationService;
import com.back.global.common.CursorPage;
import com.back.global.common.ApiResponse;
import com.back.global.common.PageRequestPolicy;
import com.back.global.common.TimeCursor;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 채팅 REST API(상태·이력). 전송도 여기서 받고, 실시간 수신은 STOMP로 한다. 모두 인증 필요. */
@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
public class ChatRoomController {

    private final ChatRoomService roomService;
    private final ChatMessageService messageService;
    private final DirectRoomService directRoomService;
    private final GroupInvitationService invitationService;

    @PostMapping("/rooms")
    public ApiResponse<ChatRoomResponse> create(@AuthenticationPrincipal Long memberId,
            @Valid @RequestBody CreateRoomRequest request) {
        return ApiResponse.success(roomService.createRoom(memberId, request));
    }

    @GetMapping("/rooms")
    public ApiResponse<CursorPage<ChatRoomSummaryResponse, TimeCursor>> list(
            @AuthenticationPrincipal Long memberId, @RequestParam(required = false) TimeCursor cursor,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(roomService.listRooms(memberId, cursor, PageRequestPolicy.size(size)));
    }

    /** 받은 메시지 요청. 최신순. */
    @GetMapping("/requests")
    public ApiResponse<CursorPage<ChatRoomSummaryResponse, TimeCursor>> requests(
            @AuthenticationPrincipal Long memberId, @RequestParam(required = false) TimeCursor cursor,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(directRoomService.getRequests(memberId, cursor, PageRequestPolicy.size(size)));
    }

    @GetMapping("/requests/count")
    public ApiResponse<ChatRequestCountResponse> requestCount(@AuthenticationPrincipal Long memberId) {
        return ApiResponse.success(new ChatRequestCountResponse(
                directRoomService.countRequests(memberId) + invitationService.countInvitations(memberId)));
    }

    /** 받은 단체방 초대. 최신순. */
    @GetMapping("/invitations")
    public ApiResponse<CursorPage<ChatInvitationResponse, Long>> invitations(@AuthenticationPrincipal Long memberId,
            @RequestParam(required = false) Long cursor, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(invitationService.getInvitations(memberId, cursor, PageRequestPolicy.size(size)));
    }

    @PostMapping("/rooms/{id}/invitations/{invitationId}/accept")
    public ApiResponse<Void> acceptInvitation(@AuthenticationPrincipal Long memberId, @PathVariable Long id,
            @PathVariable Long invitationId) {
        invitationService.accept(memberId, id, invitationId);
        return ApiResponse.success();
    }

    @PostMapping("/rooms/{id}/invitations/{invitationId}/decline")
    public ApiResponse<Void> declineInvitation(@AuthenticationPrincipal Long memberId, @PathVariable Long id,
            @PathVariable Long invitationId) {
        invitationService.decline(memberId, id, invitationId);
        return ApiResponse.success();
    }

    @PostMapping("/rooms/{id}/accept")
    public ApiResponse<Void> accept(@AuthenticationPrincipal Long memberId, @PathVariable Long id) {
        directRoomService.accept(memberId, id);
        return ApiResponse.success();
    }

    /** 거절한 사실은 보낸 사람에게 알리지 않는다. */
    @PostMapping("/rooms/{id}/decline")
    public ApiResponse<Void> decline(@AuthenticationPrincipal Long memberId, @PathVariable Long id) {
        directRoomService.decline(memberId, id);
        return ApiResponse.success();
    }

    @GetMapping("/rooms/{id}")
    public ApiResponse<ChatRoomResponse> get(@AuthenticationPrincipal Long memberId,
            @PathVariable Long id) {
        return ApiResponse.success(roomService.getRoom(memberId, id));
    }

    @GetMapping("/rooms/{id}/messages")
    public ApiResponse<CursorPage<ChatMessageResponse, Long>> messages(
            @AuthenticationPrincipal Long memberId, @PathVariable Long id,
            @RequestParam(required = false) Long cursor,
            @RequestParam(required = false) Long after,
            @RequestParam(defaultValue = "20") int size) {
        if (cursor != null && after != null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
        int limit = PageRequestPolicy.size(size);
        return ApiResponse.success(after == null
                ? messageService.history(memberId, id, cursor, limit)
                : messageService.newerThan(memberId, id, after, limit));
    }

    /** 같은 {@code clientMessageId}로 다시 보내면 이미 저장된 메시지를 돌려준다. */
    @PostMapping("/rooms/{id}/messages")
    public ApiResponse<ChatMessageResponse> send(@AuthenticationPrincipal Long memberId,
            @PathVariable Long id, @Valid @RequestBody SendMessageRequest request) {
        return ApiResponse.success(messageService.send(memberId, id, request));
    }

    @PostMapping("/rooms/{id}/participants")
    public ApiResponse<ChatRoomResponse> invite(@AuthenticationPrincipal Long memberId,
            @PathVariable Long id, @Valid @RequestBody InviteRequest request) {
        return ApiResponse.success(roomService.invite(memberId, id, request));
    }

    @DeleteMapping("/rooms/{id}/participants/me")
    public ApiResponse<Void> leave(@AuthenticationPrincipal Long memberId, @PathVariable Long id) {
        roomService.leave(memberId, id);
        return ApiResponse.success();
    }

    @PostMapping("/rooms/{id}/read")
    public ApiResponse<Void> read(@AuthenticationPrincipal Long memberId, @PathVariable Long id,
            @Valid @RequestBody ReadRequest request) {
        roomService.markRead(memberId, id, request.lastReadMessageId());
        return ApiResponse.success();
    }

}
