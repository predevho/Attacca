package com.back.global.websocket;

import com.back.domain.chat.repository.ChatParticipantRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.support.ExecutorChannelInterceptor;
import org.springframework.stereotype.Component;

/**
 * 방 메시지를 내보내기 직전에 받는 사람이 아직 활동 중인 참여자인지 확인한다.
 *
 * <p>구독할 때만 확인하면 방을 나간 뒤에도 열려 있던 구독으로 계속 받는다. 탈퇴를 신청했는데
 * 연결을 끊으라는 신호를 놓친 경우도 여기서 막는다. 실제 전송 스레드에서
 * 확인하는 {@code beforeHandle}을 써서 확인과 전송 사이의 틈을 줄인다. 받는 사람 한 세션마다
 * DB 조회가 한 번 생긴다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatDeliveryInterceptor implements ExecutorChannelInterceptor {

    /**
     * 접속 상태와 입력 중을 일으킨 회원의 번호를 담는 헤더. 본인에게는 보내지 않는다.
     * 본인에게 되돌려 주면, 차단당해 신호가 멈춘 것을 되돌아오지 않는 것으로 알 수 있다.
     */
    public static final String SIGNAL_FROM = "signal-from";

    private final StompConnections connections;
    private final ChatParticipantRepository participantRepository;

    /** null을 돌려주면 이 세션으로의 전송만 취소된다. */
    @Override
    public Message<?> beforeHandle(Message<?> message, MessageChannel channel,
            MessageHandler handler) {
        MessageHeaders headers = message.getHeaders();
        if (SimpMessageHeaderAccessor.getMessageType(headers) != SimpMessageType.MESSAGE) {
            return message; // 연결 응답, 하트비트 등
        }
        Optional<Long> roomId = ChatRoomDestination
                .roomIdOfTopic(SimpMessageHeaderAccessor.getDestination(headers));
        if (roomId.isEmpty()) {
            return message;
        }
        String sessionId = SimpMessageHeaderAccessor.getSessionId(headers);
        return canReceive(sessionId, roomId.get(), SimpMessageHeaderAccessor.getFirstNativeHeader(SIGNAL_FROM, headers))
                ? message : null;
    }

    /** 메시지의 user 헤더는 보낸 사람일 수 있으므로 쓰지 않고 세션 ID로만 받는 사람을 찾는다. */
    private boolean canReceive(String sessionId, Long roomId, String signalFrom) {
        Optional<Long> memberId = connections.findMemberId(sessionId);
        if (memberId.isEmpty() || memberId.get().toString().equals(signalFrom)) {
            return false;
        }
        try {
            return participantRepository.canReceive(roomId, memberId.get());
        } catch (RuntimeException e) {
            log.warn("참여자 확인에 실패해 채팅 전송을 막았습니다. roomId={}, sessionId={}",
                    roomId, sessionId, e);
            return false;
        }
    }
}
