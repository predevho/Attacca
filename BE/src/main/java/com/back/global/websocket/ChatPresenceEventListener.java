package com.back.global.websocket;

import com.back.domain.chat.service.ChatSignals;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/**
 * WebSocket 연결/해제 이벤트로 presence 를 갱신하고, 그 회원이 활성 참여 중인
 * 방들에 온라인/오프라인 상태를 브로드캐스트한다.
 */
@Component
@RequiredArgsConstructor
public class ChatPresenceEventListener {

    private final PresenceRegistry presenceRegistry;
    private final StompConnections connections;
    private final ChatSignals signals;
    private final SimpMessagingTemplate messagingTemplate;

    @EventListener
    public void onConnected(SessionConnectedEvent event) {
        Long memberId = memberId(event.getUser());
        if (memberId == null) {
            return;
        }
        String socketId = SimpMessageHeaderAccessor.getSessionId(event.getMessage().getHeaders());
        presenceRegistry.connected(memberId, socketId);
        // 끊긴 뒤에 이 알림이 늦게 오면 뺄 기회가 다시 없다. 넣고 나서 아직 열려 있는지 본다.
        if (connections.findMemberId(socketId).isEmpty()) {
            presenceRegistry.disconnected(memberId, socketId);
            return;
        }
        broadcastPresence(memberId);
    }

    @EventListener
    public void onDisconnected(SessionDisconnectEvent event) {
        Long memberId = memberId(event.getUser());
        // 접속으로 세기 전에 끊긴 연결이면 바뀐 것이 없다.
        if (memberId == null || !presenceRegistry.disconnected(memberId, event.getSessionId())) {
            return;
        }
        broadcastPresence(memberId);
    }

    /** 열려 있는 연결의 만료를 늦춘다. 늦추는 사이 끊긴 연결은 다시 살아나지 않게 도로 뺀다. */
    @Scheduled(fixedDelay = 30, timeUnit = TimeUnit.SECONDS)
    void keepAlive() {
        Map<String, Long> open = connections.owners();
        presenceRegistry.keepAlive(open);
        open.forEach((socketId, memberId) -> {
            if (connections.findMemberId(socketId).isEmpty()) {
                presenceRegistry.disconnected(memberId, socketId);
            }
        });
    }

    /**
     * 방 조회가 늦어진 사이 상태가 바뀔 수 있다. 보내기 직전의 상태를 차례로 보내야 옛 상태가 나중에 나가지 않는다.
     */
    private void broadcastPresence(Long memberId) {
        List<Long> roomIds = signals.roomIdsOf(memberId);
        synchronized (this) {
            Map<String, Object> payload = Map.of("type", "PRESENCE", "memberId", memberId,
                    "online", presenceRegistry.isOnline(memberId));
            for (Long roomId : roomIds) {
                messagingTemplate.convertAndSend(ChatRoomDestination.topicOf(roomId), payload,
                        Map.of(ChatDeliveryInterceptor.SIGNAL_FROM, memberId.toString()));
            }
        }
    }

    private Long memberId(Principal principal) {
        if (principal instanceof UsernamePasswordAuthenticationToken token
                && token.getPrincipal() instanceof Long id) {
            return id;
        }
        return null;
    }
}
