package com.back.domain.chat.controller;

import com.back.domain.chat.service.ChatSignals;
import com.back.global.websocket.ChatDeliveryInterceptor;
import com.back.global.websocket.ChatRoomDestination;
import java.security.Principal;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Controller;

/**
 * STOMP 실시간 핸들러. 입력 중 신호만 받는다. 메시지는 저장됐는지 답을 받아야 하므로 REST로 보낸다.
 * (인가는 StompAuthChannelInterceptor 가 SEND 프레임에서 이미 검증)
 */
@Controller
@RequiredArgsConstructor
public class ChatStompController {

    private final SimpMessagingTemplate messagingTemplate;
    private final ChatSignals signals;

    @MessageMapping("/rooms/{roomId}/typing")
    public void typing(@DestinationVariable Long roomId, Principal principal) {
        Long senderId = memberId(principal);
        if (!signals.isAllowed(roomId, senderId)) {
            return;
        }
        messagingTemplate.convertAndSend(ChatRoomDestination.topicOf(roomId),
                Map.of("type", "TYPING", "senderId", senderId),
                Map.of(ChatDeliveryInterceptor.SIGNAL_FROM, senderId.toString()));
    }

    private Long memberId(Principal principal) {
        if (principal instanceof UsernamePasswordAuthenticationToken token
                && token.getPrincipal() instanceof Long id) {
            return id;
        }
        throw new IllegalStateException("인증되지 않은 STOMP 세션");
    }
}
