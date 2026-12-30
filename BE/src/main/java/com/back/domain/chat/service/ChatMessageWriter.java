package com.back.domain.chat.service;

import com.back.domain.chat.dto.request.SendMessageRequest;
import com.back.domain.chat.entity.ChatMessage;
import com.back.domain.chat.entity.ChatRoom;
import com.back.domain.chat.repository.ChatMessageRepository;
import com.back.domain.chat.repository.ChatRoomRepository;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 메시지를 저장하는 짧은 트랜잭션. 방을 잠그고 있으므로 표시정보 조회와 방송은 여기서 하지 않는다.
 *
 * <p>한 방의 메시지를 차례로 저장해 <b>번호 순서와 커밋 순서를 같게</b> 한다. 그러지 않으면 "이 번호 다음"을
 * 조회한 화면이, 번호는 앞이지만 늦게 커밋된 메시지를 영영 놓친다.
 */
@Component
@RequiredArgsConstructor
class ChatMessageWriter {

    private final ChatRoomRepository roomRepository;
    private final ChatRoomService roomService;
    private final DirectRoomService directRoomService;
    private final ChatMessageRepository messageRepository;

    /** {@code created}가 false면 같은 번호로 이미 저장된 메시지다. */
    record Written(ChatMessage message, boolean created) {
    }

    @Transactional
    public Written write(Long senderId, Long roomId, SendMessageRequest request) {
        directRoomService.lockMembersOf(roomId);
        ChatRoom room = roomRepository.findByIdForUpdate(roomId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CHAT_ROOM_NOT_FOUND));
        roomService.assertActiveParticipant(roomId, senderId);

        LocalDateTime now = LocalDateTime.now();
        // 다시 보낸 메시지면 요청 상태를 바꾸거나 한도를 따지지 않는다. 첫 메시지의 응답을 잃었을 때도 같은 답을 준다.
        if (room.isDirect() && !messageRepository.existsBySenderIdAndClientMessageId(senderId, request.clientMessageId())) {
            directRoomService.beforeNewMessage(room, senderId);
        }
        // 같은 번호를 다른 방에 동시에 보내면 방 잠금으로는 막지 못한다. DB가 한쪽만 저장한다.
        boolean created = messageRepository.insertIfAbsent(
                roomId, senderId, request.clientMessageId(), request.content(), now) == 1;
        ChatMessage message = messageRepository
                .findBySenderIdAndClientMessageId(senderId, request.clientMessageId()).orElseThrow();
        if (!message.getRoomId().equals(roomId) || !message.getContent().equals(request.content())) {
            throw new BusinessException(ErrorCode.CHAT_MESSAGE_ID_REUSED);
        }
        if (created) {
            room.updateLastMessageAt(now);
        }
        return new Written(message, created);
    }
}
