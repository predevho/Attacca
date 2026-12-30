package com.back.domain.chat.service;

import com.back.domain.chat.dto.request.SendMessageRequest;
import com.back.domain.chat.dto.response.ChatMessageResponse;
import com.back.domain.chat.entity.ChatMessage;
import com.back.domain.chat.repository.ChatMessageRepository;
import com.back.domain.chat.repository.ChatRoomRepository;
import com.back.global.common.CursorPage;
import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.member.service.MemberQueryService;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.websocket.ChatRoomDestination;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 메시지 전송·이력 조회. 인가는 ChatRoomService.assertActiveParticipant 재사용. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatMessageService {

    private final ChatMessageWriter writer;
    private final ChatMessageRepository messageRepository;
    private final ChatRoomRepository roomRepository;
    private final ChatRoomService roomService;
    private final MemberQueryService memberQueryService;
    private final SimpMessagingTemplate messagingTemplate;

    /**
     * 저장하고, 커밋한 뒤에 방송한다. 방송하지 못해도 저장됐으므로 성공으로 답한다. 받는 화면은 따라잡기로 채운다.
     * 다시 보낸 메시지는 이미 저장된 것을 돌려주고 방송하지 않는다.
     */
    public ChatMessageResponse send(Long senderId, Long roomId, SendMessageRequest request) {
        ChatMessageWriter.Written written = writer.write(senderId, roomId, request);
        ChatMessageResponse response = toResponse(written.message());
        if (written.created()) {
            try {
                messagingTemplate.convertAndSend(ChatRoomDestination.topicOf(roomId), response);
            } catch (MessagingException e) {
                log.warn("저장한 메시지를 방송하지 못했습니다. roomId={}, messageId={}", roomId, response.id(), e);
            }
        }
        return response;
    }

    /**
     * 최신부터 과거로. 참여 확인과 메시지 조회가 같은 시점을 본다. 확인 직후 나간 사람에게 그 뒤의 메시지를 주지 않는다.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CursorPage<ChatMessageResponse, Long> history(Long memberId, Long roomId, Long cursor, int size) {
        requireReadable(memberId, roomId);
        return toPage(messageRepository.findHistory(roomId, cursor, PageRequest.of(0, size + 1)), size);
    }

    /** {@code after} 다음 메시지를 오래된 것부터. {@code nextCursor}가 있으면 그 값을 다음 {@code after}로 이어 읽는다. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CursorPage<ChatMessageResponse, Long> newerThan(Long memberId, Long roomId, Long after, int size) {
        requireReadable(memberId, roomId);
        return toPage(messageRepository.findAfter(roomId, after, PageRequest.of(0, size + 1)), size);
    }

    private void requireReadable(Long memberId, Long roomId) {
        if (!roomRepository.existsById(roomId)) {
            throw new BusinessException(ErrorCode.CHAT_ROOM_NOT_FOUND);
        }
        roomService.assertActiveParticipant(roomId, memberId);
    }

    /** 하나 더 읽어 온 {@code rows}로 다음 쪽이 있는지 가린다. */
    private CursorPage<ChatMessageResponse, Long> toPage(List<ChatMessage> rows, int size) {
        boolean hasNext = rows.size() > size;
        List<ChatMessage> page = hasNext ? rows.subList(0, size) : rows;
        Map<Long, MemberDisplay> senders = memberQueryService.findDisplaysByIds(
                page.stream().map(ChatMessage::getSenderId).collect(Collectors.toSet()));
        return new CursorPage<>(page.stream().map(m -> toResponse(m, senders.get(m.getSenderId()))).toList(),
                hasNext ? page.get(size - 1).getId() : null);
    }

    private ChatMessageResponse toResponse(ChatMessage m) {
        MemberDisplay sender = memberQueryService.findDisplaysByIds(Set.of(m.getSenderId()))
                .get(m.getSenderId());
        return toResponse(m, sender);
    }

    private ChatMessageResponse toResponse(ChatMessage m, MemberDisplay sender) {
        return new ChatMessageResponse(m.getId(), m.getRoomId(), sender, m.getContent(),
                m.getCreatedAt(), m.getClientMessageId());
    }
}
