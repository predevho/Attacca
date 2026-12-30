package com.back.global.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.back.domain.chat.service.ChatSignals;
import com.back.support.TestRedis;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/** 연결과 해제 알림이 겹치거나 순서가 바뀌어도 접속 상태가 맞아야 한다. */
class ChatPresenceEventListenerTest {

    private static final Long MEMBER = 1L;
    private static final StringRedisTemplate REDIS = TestRedis.template();
    private static final Map<String, Object> FROM_ME = Map.of(ChatDeliveryInterceptor.SIGNAL_FROM, "1");

    private final PresenceRegistry registry = new PresenceRegistry(REDIS, Clock.systemUTC());
    private final StompConnections connections = new StompConnections();
    private final WebSocketHandler sockets = connections.decorate(mock(WebSocketHandler.class));
    private final SimpMessagingTemplate messaging = mock(SimpMessagingTemplate.class);
    private final ChatSignals signals = mock(ChatSignals.class);
    private final ChatPresenceEventListener listener =
            new ChatPresenceEventListener(registry, connections, signals, messaging);

    @BeforeEach
    void setUp() {
        REDIS.delete("chat:presence:" + MEMBER);
        given(signals.roomIdsOf(MEMBER)).willReturn(List.of(5L));
    }

    @Test
    void 연결되면_알리고_마지막_탭이_끊기면_다시_알린다() throws Exception {
        open("a");
        listener.onConnected(connected("a"));
        verify(messaging).convertAndSend("/topic/rooms.5", presence(true), FROM_ME);

        close("a");
        listener.onDisconnected(disconnected("a"));
        verify(messaging).convertAndSend("/topic/rooms.5", presence(false), FROM_ME);
        assertThat(registry.isOnline(MEMBER)).isFalse();
    }

    @Test
    void 연결이_끝나기_전에_끊긴_탭과_두_번_온_해제는_다른_탭에_영향이_없다() throws Exception {
        open("a");
        listener.onConnected(connected("a"));

        listener.onDisconnected(disconnected("b"));
        listener.onDisconnected(disconnected("b"));

        assertThat(registry.isOnline(MEMBER)).isTrue();
        verify(messaging, never()).convertAndSend("/topic/rooms.5", presence(false), FROM_ME);
    }

    @Test
    void 끊긴_뒤에_늦게_온_연결_알림은_접속으로_세지_않는다() throws Exception {
        open("a");
        close("a");
        listener.onDisconnected(disconnected("a"));

        listener.onConnected(connected("a"));

        assertThat(registry.isOnline(MEMBER)).isFalse();
        verify(messaging, never()).convertAndSend(anyString(), any(Object.class), anyMap());
    }

    @Test
    void 방을_찾는_사이_끊겼으면_접속했다고_알리지_않는다() throws Exception {
        open("a");
        given(signals.roomIdsOf(MEMBER)).willAnswer(call -> {
            registry.disconnected(MEMBER, "a");
            return List.of(5L);
        });

        listener.onConnected(connected("a"));

        verify(messaging, never()).convertAndSend("/topic/rooms.5", presence(true), FROM_ME);
    }

    @Test
    void 만료를_늦출_때_열린_연결만_남기고_비워진_Redis도_다시_채운다() throws Exception {
        open("a");
        listener.onConnected(connected("a"));
        REDIS.delete("chat:presence:" + MEMBER);

        listener.keepAlive();

        assertThat(registry.isOnline(MEMBER)).isTrue();
        close("a");
        listener.onDisconnected(disconnected("a"));
        listener.keepAlive();
        assertThat(registry.isOnline(MEMBER)).isFalse();
    }

    private void open(String socketId) throws Exception {
        sockets.afterConnectionEstablished(socket(socketId));
        assertThat(connections.register(socketId, MEMBER, "sid")).isTrue();
    }

    private void close(String socketId) throws Exception {
        sockets.afterConnectionClosed(socket(socketId), CloseStatus.NORMAL);
    }

    private static WebSocketSession socket(String socketId) {
        WebSocketSession socket = mock(WebSocketSession.class);
        given(socket.getId()).willReturn(socketId);
        return socket;
    }

    private static Object presence(boolean online) {
        return Map.of("type", "PRESENCE", "memberId", MEMBER, "online", online);
    }

    private SessionConnectedEvent connected(String socketId) {
        return new SessionConnectedEvent(this, message(socketId), user());
    }

    private SessionDisconnectEvent disconnected(String socketId) {
        return new SessionDisconnectEvent(this, message(socketId), socketId, CloseStatus.NORMAL, user());
    }

    private static Message<byte[]> message(String socketId) {
        return MessageBuilder.withPayload(new byte[0])
                .setHeader(SimpMessageHeaderAccessor.SESSION_ID_HEADER, socketId).build();
    }

    private static UsernamePasswordAuthenticationToken user() {
        return new UsernamePasswordAuthenticationToken(MEMBER, null, List.of());
    }
}
