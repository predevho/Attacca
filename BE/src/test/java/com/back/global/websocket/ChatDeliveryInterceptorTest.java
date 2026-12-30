package com.back.global.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.back.domain.chat.repository.ChatParticipantRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;

class ChatDeliveryInterceptorTest {

    private static final Long ROOM = 7L;
    private static final Long SENDER = 1L;
    private static final Long RECIPIENT = 2L;
    private static final String SESSION = "recipient-session";

    private final ChatParticipantRepository repository = mock(ChatParticipantRepository.class);
    private final StompConnections connections = new StompConnections();
    private final WebSocketSession socket = mock(WebSocketSession.class);
    private final WebSocketHandler sockets = connections.decorate(mock(WebSocketHandler.class));
    private final ChatDeliveryInterceptor interceptor =
            new ChatDeliveryInterceptor(connections, repository);

    @BeforeEach
    void setUp() throws Exception {
        given(socket.getId()).willReturn(SESSION);
        sockets.afterConnectionEstablished(socket);
        connections.register(SESSION, RECIPIENT, "sid");
        given(repository.canReceive(ROOM, SENDER)).willReturn(true);
    }

    @Test
    void 받는_사람이_참여자면_전달한다() {
        given(repository.canReceive(ROOM, RECIPIENT)).willReturn(true);
        Message<?> message = roomMessage(SESSION);

        assertThat(interceptor.beforeHandle(message, null, null)).isSameAs(message);
    }

    @Test
    void 보낸_사람이_참여자여도_받는_사람이_나갔으면_막는다() {
        assertThat(interceptor.beforeHandle(roomMessage(SESSION), null, null)).isNull();
    }

    @Test
    void 접속과_입력_중_신호는_일으킨_본인에게_되돌려_주지_않는다() {
        given(repository.canReceive(ROOM, RECIPIENT)).willReturn(true);
        for (Long from : List.of(SENDER, RECIPIENT)) {
            SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
            accessor.setSessionId(SESSION);
            accessor.setDestination("/topic/rooms." + ROOM);
            accessor.addNativeHeader(ChatDeliveryInterceptor.SIGNAL_FROM, from.toString());
            Message<?> signal = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

            assertThat(interceptor.beforeHandle(signal, null, null)).isEqualTo(from.equals(RECIPIENT) ? null : signal);
        }
    }

    @Test
    void 누구의_세션인지_모르면_막는다() {
        assertThat(interceptor.beforeHandle(roomMessage("unknown"), null, null)).isNull();
    }

    @Test
    void 참여자_조회가_실패하면_막는다() {
        given(repository.canReceive(ROOM, RECIPIENT))
                .willThrow(new QueryTimeoutException("timeout"));

        assertThat(interceptor.beforeHandle(roomMessage(SESSION), null, null)).isNull();
    }

    @Test
    void 연결_응답은_조회_없이_통과한다() {
        Message<?> ack = message(SimpMessageType.CONNECT_ACK, null, "unknown");

        assertThat(interceptor.beforeHandle(ack, null, null)).isSameAs(ack);
        verifyNoInteractions(repository);
    }

    @Test
    void 연결이_끊기면_주인을_지우고_늦은_등록도_남기지_않는다() throws Exception {
        sockets.afterConnectionClosed(socket, CloseStatus.NORMAL);
        assertThat(connections.findMemberId(SESSION)).isEmpty();

        connections.register(SESSION, RECIPIENT, "sid");
        assertThat(connections.findMemberId(SESSION)).isEmpty();
    }

    @Test
    void 로그인이_끝나면_소켓이_닫히기_전이라도_전달하지_않는다() {
        given(repository.canReceive(ROOM, RECIPIENT)).willReturn(true);

        connections.close("sid");

        assertThat(interceptor.beforeHandle(roomMessage(SESSION), null, null)).isNull();
    }

    private static Message<?> roomMessage(String sessionId) {
        return message(SimpMessageType.MESSAGE, "/topic/rooms." + ROOM, sessionId);
    }

    /** user 헤더에는 항상 보낸 사람을 넣어, 받는 사람으로 착각하지 않는지 함께 본다. */
    private static Message<?> message(SimpMessageType type, String destination, String sessionId) {
        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(type);
        accessor.setSessionId(sessionId);
        accessor.setUser(new UsernamePasswordAuthenticationToken(SENDER, null, List.of()));
        if (destination != null) {
            accessor.setDestination(destination);
        }
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
