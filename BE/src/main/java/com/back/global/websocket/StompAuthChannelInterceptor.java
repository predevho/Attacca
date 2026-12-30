package com.back.global.websocket;

import com.back.domain.chat.repository.ChatParticipantRepository;
import com.back.global.security.AccessTokenAuthenticator;
import com.back.global.security.MemberAccessProvider;
import com.back.global.security.session.SessionChecker;
import com.back.global.security.session.SessionChecker.Result;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * STOMP 인바운드 채널 가로채기.
 * CONNECT: Authorization 헤더의 access JWT 와 로그인 세션을 확인해 Principal(memberId) 설정.
 * SUBSCRIBE/SEND: 허용된 방 주소인지, 그 방의 활성 참여자인지 인가. 그 외 주소와 명령은 모두 거부한다.
 *
 * <p>통과한 프레임은 RabbitMQ로 그대로 넘어간다. RabbitMQ는 구독 헤더로 지워지지 않는 큐를 만들거나 한 번에 받는 양을
 * 바꿀 수 있게 하므로, 우리 화면이 쓰는 헤더만 남긴다. 토큰도 넘기지 않는다.
 */
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final Set<String> CONNECT_HEADERS = Set.of("accept-version", "heart-beat", "host");
    private static final Set<String> SUBSCRIPTION_HEADERS = Set.of("id", "destination", "receipt");

    private final AccessTokenAuthenticator authenticator;
    private final SessionChecker sessionChecker;
    private final MemberAccessProvider memberAccessProvider;
    private final ChatParticipantRepository participantRepository;
    private final StompConnections connections;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor
                .getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        switch (accessor.getCommand()) {
            case CONNECT, STOMP -> { // STOMP 는 CONNECT 와 같은 연결 명령
                authenticate(accessor);
                keepOnly(CONNECT_HEADERS, accessor);
            }
            case SUBSCRIBE -> {
                authorizeSubscribe(accessor);
                keepOnly(SUBSCRIPTION_HEADERS, accessor);
            }
            case UNSUBSCRIBE -> keepOnly(SUBSCRIPTION_HEADERS, accessor);
            case SEND -> authorizeSend(accessor);
            case DISCONNECT -> {
                // 언제든 끊을 수 있다
            }
            default -> throw new IllegalArgumentException("허용되지 않은 명령입니다.");
        }
        return message;
    }

    private static void keepOnly(Set<String> allowed, StompHeaderAccessor accessor) {
        for (String name : List.copyOf(accessor.toNativeHeaderMap().keySet())) {
            if (!allowed.contains(name)) {
                accessor.removeNativeHeader(name);
            }
        }
    }

    private void authenticate(StompHeaderAccessor accessor) {
        String bearer = accessor.getFirstNativeHeader("Authorization");
        if (bearer == null || !bearer.startsWith("Bearer ")) {
            throw new IllegalArgumentException("인증 토큰이 없습니다.");
        }
        try {
            Authentication authentication = authenticator
                    .authenticateMember(bearer.substring("Bearer ".length()));
            Long memberId = (Long) authentication.getPrincipal();
            String sid = (String) authentication.getDetails();
            if (!connections.register(accessor.getSessionId(), memberId, sid)) {
                throw new IllegalArgumentException("이미 끊겼거나 로그인한 연결입니다.");
            }
            // 확인한 뒤 등록하기 전에 로그인이 끝났으면 종료 신호가 이 연결을 찾지 못한다. 등록하고 다시 본다.
            // Redis에 닿지 못해 세션을 모를 때도 탈퇴를 신청한 회원은 DB로 걸러낸다.
            if (sessionChecker.check(sid, memberId) == Result.ENDED || !isActive(memberId)) {
                connections.close(sid);
                throw new IllegalArgumentException("로그인이 끝났습니다.");
            }
            accessor.setUser(authentication);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("유효하지 않은 토큰입니다.", e);
        }
    }

    private void authorizeSubscribe(StompHeaderAccessor accessor) {
        Long roomId = ChatRoomDestination.roomIdOfTopic(accessor.getDestination())
                .orElseThrow(() -> new IllegalArgumentException("허용되지 않은 구독 대상입니다."));
        assertActiveParticipant(accessor, roomId);
    }

    /**
     * 클라이언트 SEND 는 실제 핸들러가 있는 주소로만 허용한다.
     * /topic, /user 등 브로커 목적지로의 SEND 는 브로커가 구독자에게 그대로 릴레이하여
     * @MessageMapping 핸들러(참여자 검증·영속화)를 우회할 수 있으므로 차단한다.
     */
    private void authorizeSend(StompHeaderAccessor accessor) {
        Long roomId = ChatRoomDestination.roomIdOfApp(accessor.getDestination())
                .orElseThrow(() -> new IllegalArgumentException("허용되지 않은 전송 대상입니다."));
        // 종료 신호를 놓친 연결이라도 탈퇴를 신청한 회원의 메시지는 저장하지 않는다.
        if (!connections.findMemberId(accessor.getSessionId()).filter(this::isActive).isPresent()) {
            throw new IllegalArgumentException("로그인이 끝났습니다.");
        }
        assertActiveParticipant(accessor, roomId);
    }

    private boolean isActive(Long memberId) {
        return memberAccessProvider.findActive(memberId).isPresent();
    }

    private void assertActiveParticipant(StompHeaderAccessor accessor, Long roomId) {
        // 로그인이 끝난 연결은 소켓이 닫히기 전이라도 주인이 없다.
        boolean participant = connections.findMemberId(accessor.getSessionId())
                .filter(memberId -> participantRepository
                        .existsByRoomIdAndMemberIdAndLeftAtIsNull(roomId, memberId))
                .isPresent();
        if (!participant) {
            throw new IllegalArgumentException("채팅방 참여자만 접근할 수 있습니다."); // NOT_ROOM_PARTICIPANT
        }
    }
}
