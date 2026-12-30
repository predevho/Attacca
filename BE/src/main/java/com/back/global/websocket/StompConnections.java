package com.back.global.websocket;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;
import org.springframework.web.socket.handler.WebSocketHandlerDecoratorFactory;

/**
 * 이 서버에 붙은 채팅 연결과 그 주인(회원, 로그인 세션)을 보관한다.
 *
 * <p>나가는 메시지에는 받는 사람 정보가 없고 소켓 ID만 있어서 필요하다. 로그인이 끝나면 여기서 찾아 연결을 끊는다.
 * 소켓이 열려 있는 동안만 보관하므로, 끊긴 뒤에 늦게 등록해도 남지 않는다.
 */
@Slf4j
@Component
public class StompConnections implements WebSocketHandlerDecoratorFactory {

    /** 화면은 이 코드를 받으면 다시 연결하지 않고 로그인을 안내한다. */
    public static final CloseStatus LOGIN_ENDED = new CloseStatus(4001, "login ended");

    private record Owner(Long memberId, String sid) {
    }

    /** {@code owner}는 STOMP CONNECT로 로그인을 확인하기 전에 null이다. 로그인이 끝나면 연결째 지운다. */
    private record Connection(WebSocketSession socket, Owner owner) {
    }

    private final Map<String, Connection> connections = new ConcurrentHashMap<>();

    @Override
    public WebSocketHandler decorate(WebSocketHandler handler) {
        return new WebSocketHandlerDecorator(handler) {
            @Override
            public void afterConnectionEstablished(WebSocketSession socket) throws Exception {
                connections.put(socket.getId(), new Connection(socket, null));
                super.afterConnectionEstablished(socket);
            }

            @Override
            public void afterConnectionClosed(WebSocketSession socket, CloseStatus status) throws Exception {
                connections.remove(socket.getId());
                super.afterConnectionClosed(socket, status);
            }
        };
    }

    /**
     * 소켓의 주인을 정한다. 한 번만 할 수 있다.
     *
     * @return 이미 끊겼거나 끊는 중이거나 주인이 있으면 false
     */
    public boolean register(String socketId, Long memberId, String sid) {
        Connection connection = connections.get(socketId);
        return connection != null && connection.owner() == null
                && connections.replace(socketId, connection,
                        new Connection(connection.socket(), new Owner(memberId, sid)));
    }

    public Optional<Long> findMemberId(String socketId) {
        return Optional.ofNullable(socketId).map(connections::get)
                .map(Connection::owner).map(Owner::memberId);
    }

    /** 이 서버에 열려 있는 연결(소켓 ID)과 그 회원. */
    Map<String, Long> owners() {
        Map<String, Long> owners = new HashMap<>();
        connections.forEach((socketId, connection) -> {
            if (connection.owner() != null) {
                owners.put(socketId, connection.owner().memberId());
            }
        });
        return owners;
    }

    /** 끝난 로그인의 연결을 모두 끊는다. */
    public void close(String sid) {
        connections.forEach((socketId, connection) -> {
            // 먼저 지운다. 소켓이 닫히기 전이라도 보내기와 받기가 바로 멈추고, 다시 등록할 수도 없다.
            if (connection.owner() != null && connection.owner().sid().equals(sid)
                    && connections.remove(socketId, connection)) {
                // 상대가 받지 않는 소켓은 닫는 데 오래 걸릴 수 있어 다른 연결을 기다리게 하지 않는다.
                Thread.startVirtualThread(() -> closeSocket(connection.socket()));
            }
        });
    }

    /**
     * 로그인이 끝난 연결을 찾아 끊는다. 한 로그인으로 여러 탭을 열어도 한 번만 묻는다.
     *
     * @param ended (회원 ID, 로그인 세션 ID)를 받아 끝났는지 답한다
     */
    public void closeEnded(BiPredicate<Long, String> ended) {
        connections.values().stream()
                .map(Connection::owner)
                .filter(owner -> owner != null)
                .distinct()
                .filter(owner -> ended.test(owner.memberId(), owner.sid()))
                .forEach(owner -> close(owner.sid()));
    }

    private static void closeSocket(WebSocketSession socket) {
        try {
            socket.close(LOGIN_ENDED);
        } catch (IOException | RuntimeException e) {
            log.debug("이미 끊긴 채팅 연결입니다. socketId={}", socket.getId(), e);
        }
    }
}
