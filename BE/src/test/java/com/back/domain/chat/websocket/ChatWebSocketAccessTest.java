package com.back.domain.chat.websocket;

import static com.back.support.TestMessages.message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.domain.chat.dto.request.CreateRoomRequest;
import com.back.domain.chat.dto.request.InviteRequest;
import com.back.domain.chat.entity.RoomType;
import com.back.domain.chat.service.ChatMessageService;
import com.back.domain.chat.service.ChatRoomService;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.global.security.jwt.JwtProvider;
import com.back.support.TestLogin;
import com.back.global.websocket.StompConnections;
import com.back.support.TestRabbit;
import com.back.support.TestRooms;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.user.SimpSession;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.InterceptableChannel;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.messaging.WebSocketStompClient;

/**
 * 채팅 소켓 접근 통제 테스트: 허용된 주소만 구독·전송할 수 있고, 방을 나가면 수신이 멈춘다.
 * 실제 소켓 스레드가 DB를 읽으므로 테스트 트랜잭션을 쓰지 않고 매번 고유한 회원을 만든다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ChatWebSocketAccessTest {

    private static final long RECEIVE_TIMEOUT_MS = 3_000;
    /** 대조군이 받은 뒤에도 늦게 도착하는 프레임이 없는지 확인하는 시간. */
    private static final long SILENCE_MS = 500;

    @LocalServerPort int port;
    @Autowired ChatRoomService roomService;
    @Autowired JdbcTemplate jdbc;
    @Autowired ChatMessageService messageService;
    @Autowired MemberRepository memberRepository;
    @Autowired JwtProvider jwtProvider;
    @Autowired TestLogin testLogin;
    @Autowired SimpMessagingTemplate messagingTemplate;
    @Autowired TransactionTemplate transactionTemplate;
    @Autowired SimpUserRegistry userRegistry;
    @Autowired StompConnections connections;
    @Autowired @Qualifier("clientInboundChannel") MessageChannel clientInboundChannel;

    private final BlockingQueue<Throwable> inboundFailures = new LinkedBlockingQueue<>();
    private final ChannelInterceptor failureCapture = new ChannelInterceptor() {
        @Override
        public void afterSendCompletion(Message<?> message, MessageChannel channel, boolean sent,
                Exception ex) {
            if (ex != null) {
                inboundFailures.add(ex);
            }
        }
    };
    private final List<StompSession> sessions = new ArrayList<>();
    private final List<WebSocketSession> rawSockets = new ArrayList<>();

    private WebSocketStompClient stompClient;
    private Long alice;
    private Long bob;
    private Long carol;
    private Long outsider;
    private Long roomId;

    @BeforeEach
    void setUp() {
        stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        stompClient.setMessageConverter(new MappingJackson2MessageConverter());
        // 거부 사유는 ERROR 프레임에 실리지 않으므로 서버 채널에서 원본 예외를 잡는다.
        ((InterceptableChannel) clientInboundChannel).addInterceptor(0, failureCapture);

        alice = saveMember("alice");
        bob = saveMember("bob");
        carol = saveMember("carol");
        outsider = saveMember("out");
        roomId = createGroupRoom();
    }

    @AfterEach
    void tearDown() throws Exception {
        for (WebSocketSession socket : rawSockets) {
            socket.close();
        }
        ((InterceptableChannel) clientInboundChannel).removeInterceptor(failureCapture);
        for (StompSession session : sessions) {
            try {
                session.disconnect();
            } catch (MessageDeliveryException | IllegalStateException e) {
                // 거부 테스트에서는 서버가 이미 연결을 끊었다.
            }
        }
    }

    // ---------- 구독·전송 주소 ----------

    @ParameterizedTest
    @ValueSource(strings = {
            // RabbitMQ에서 *와 #는 모든 방을 뜻한다
            "/topic/#", "/topic/*", "/topic/rooms.*", "/topic/rooms.#", "/topic/#.{ROOM}", "/topic/*.{ROOM}",
            "/topic/rooms.{ROOM}.#", "/topic/rooms%2E{ROOM}", "/topic/rooms", "/topic/rooms.", "/topic/other",
            "/topic//rooms.{ROOM}", "/topic/rooms.{ROOM}/", "/topic/rooms.{ROOM}.anything", "/topic/rooms/{ROOM}",
            "/topic/rooms.0", "/topic/rooms.-1", "/topic/rooms.+{ROOM}", "/topic/rooms.0{ROOM}",
            "/topic/rooms.99999999999999999999", "/user/queue/x", "/user/**", "/**", "/app/rooms/{ROOM}",
            "/queue/rooms.{ROOM}", "/exchange/amq.topic/rooms.{ROOM}", "/amq/queue/rooms.{ROOM}",
            "/temp-queue/rooms.{ROOM}", "/reply-queue/rooms.{ROOM}"})
    void 방_주소가_아니면_참여자여도_구독이_거부된다(String destination) throws Exception {
        StompSession session = connect(alice);

        session.subscribe(destination.replace("{ROOM}", roomId.toString()), ignoringHandler());

        assertRejected("허용되지 않은 구독 대상");
    }

    @Test
    void 비참여자는_방을_구독할_수_없다() throws Exception {
        connect(outsider).subscribe(topic(roomId), ignoringHandler());

        assertRejected("채팅방 참여자만");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/app//rooms/{ROOM}/typing", "/app/rooms//{ROOM}/typing", "/app/rooms/{ROOM}/typing/",
            "/app/rooms/{ROOM}", "/app/rooms/{ROOM}/send", "/app/other"})
    void 정해진_전송_주소가_아니면_거부된다(String destination) throws Exception {
        connect(outsider).send(destination.replace("{ROOM}", roomId.toString()), Map.of());

        assertRejected("허용되지 않은 전송 대상");
    }

    @Test
    void 온보딩_티켓으로는_연결할_수_없다() throws Exception {
        String id = "social" + UUID.randomUUID().toString().substring(0, 8);
        String ticket = jwtProvider.createOnboardingTicket(
                memberRepository.save(Member.createSocial(id + "@x.com", id)).getId());

        assertThatThrownBy(() -> connect(ticket)).isInstanceOf(ExecutionException.class);
        assertRejected("토큰 종류가 올바르지 않습니다");
    }

    @Test
    void 연결_명령을_STOMP로_보내도_토큰이_없으면_거부된다() throws Exception {
        sendRawFrames("STOMP\naccept-version:1.2\nhost:localhost\n\n\0");

        assertRejected("인증 토큰이 없습니다");
    }

    @Test
    void 연결_인증_없이_구독하면_거부된다() throws Exception {
        sendRawFrames("SUBSCRIBE\nid:0\ndestination:/topic/rooms." + roomId + "\n\n\0");

        assertRejected("채팅방 참여자만");
    }

    @Test
    void 구독_주소_헤더를_두_번_보내도_다른_방은_받지_못한다() throws Exception {
        TestRooms.acquaint(jdbc, bob, carol);
        Long secretRoomId = roomService.createRoom(bob,
                new CreateRoomRequest(RoomType.GROUP, List.of(carol), "비공개")).id();
        BlockingQueue<String> frames = sendRawFrames(connectFrame(),
                "SUBSCRIBE\nid:0\ndestination:/topic/rooms." + roomId
                        + "\ndestination:/topic/rooms." + secretRoomId + "\n\n\0");
        BlockingQueue<Map<?, ?>> bobInbox = subscribe(connect(bob), secretRoomId);

        messagingTemplate.convertAndSend(topic(secretRoomId), Map.of("content", "secret"));
        assertReceives(bobInbox, content("secret"));
        Thread.sleep(SILENCE_MS);

        assertThat(frames).noneMatch(frame -> frame.contains("secret")
                || frame.contains(topic(secretRoomId)));
    }

    @Test
    void 구독_헤더로_RabbitMQ에_지워지지_않는_큐를_만들_수_없다() throws Exception {
        String queue = "evil-" + UUID.randomUUID();
        BlockingQueue<String> frames = sendRawFrames(connectFrame(),
                "SUBSCRIBE\nid:0\nreceipt:done\ndestination:/topic/rooms." + roomId + "\ndurable:true"
                        + "\nauto-delete:false\nexclusive:false\nx-queue-name:" + queue + "\nack:client\n\n\0");
        assertThat(frames.poll(RECEIVE_TIMEOUT_MS, TimeUnit.MILLISECONDS)).startsWith("RECEIPT");

        assertThat(TestRabbit.ctl("list_queues", "name", "durable", "auto_delete"))
                .contains("true").doesNotContain(queue);
        rawSockets.getFirst().close();
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(RECEIVE_TIMEOUT_MS);
        while (TestRabbit.ctl("list_bindings").contains("rooms." + roomId) && System.nanoTime() < deadline) {
            Thread.sleep(100);
        }
        assertThat(TestRabbit.ctl("list_bindings")).doesNotContain("rooms." + roomId);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ACK\nid:0", "NACK\nid:0", "BEGIN\ntransaction:t", "COMMIT\ntransaction:t",
            "ABORT\ntransaction:t"})
    void 화면이_쓰지_않는_명령은_RabbitMQ로_넘기지_않는다(String frame) throws Exception {
        sendRawFrames(connectFrame(), frame + "\n\n\0");

        assertRejected("허용되지 않은 명령");
    }

    // ---------- 퇴장 후 수신 ----------

    @Test
    void 방을_나가면_열려_있던_모든_탭에서_수신이_멈춘다() throws Exception {
        Long otherRoomId = createGroupRoom();
        StompSession bobSession = connect(bob);
        StompSession aliceTab1 = connect(alice);
        StompSession aliceTab2 = connect(alice);
        BlockingQueue<Map<?, ?>> bobInbox = subscribe(bobSession, roomId);
        BlockingQueue<Map<?, ?>> tab1 = subscribe(aliceTab1, roomId);
        BlockingQueue<Map<?, ?>> tab2 = subscribe(aliceTab2, roomId);
        BlockingQueue<Map<?, ?>> aliceOther = subscribe(aliceTab1, otherRoomId);

        sendMessage(bob, roomId, "나가기 전");
        assertReceives(tab1, content("나가기 전"));
        assertReceives(tab2, content("나가기 전"));
        assertReceives(bobInbox, content("나가기 전"));

        roomService.leave(alice, roomId);
        tab1.clear();
        tab2.clear();

        sendMessage(bob, roomId, "나간 뒤");
        // 접속 상태와 입력 중. 본인에게는 돌아오지 않으므로 다른 참여자가 일으킨다.
        connect(carol).send("/app/rooms/" + roomId + "/typing", Map.of());
        assertReceives(bobInbox, content("나간 뒤"), type("TYPING"),
                type("PRESENCE").and(m -> carol.equals(((Number) m.get("memberId")).longValue())));
        assertThat(tab1.poll(SILENCE_MS, TimeUnit.MILLISECONDS)).isNull();
        assertThat(tab2.poll(SILENCE_MS, TimeUnit.MILLISECONDS)).isNull();

        sendMessage(bob, otherRoomId, "다른 방");
        assertReceives(aliceOther, content("다른 방"));
        assertThat(tab1).as("늦게 도착한 프레임도 없어야 한다").isEmpty();
        assertThat(tab2).as("늦게 도착한 프레임도 없어야 한다").isEmpty();
    }

    @Test
    void 탭_하나를_닫으면_그_세션만_정리되고_다른_탭은_계속_받는다() throws Exception {
        StompSession closing = connect(alice);
        subscribe(closing, roomId);
        String closingId = serverSessionIds(alice).iterator().next();
        BlockingQueue<Map<?, ?>> remaining = subscribe(connect(alice), roomId);
        assertThat(connections.findMemberId(closingId)).contains(alice);

        closing.disconnect();
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(RECEIVE_TIMEOUT_MS);
        while (connections.findMemberId(closingId).isPresent() && System.nanoTime() < deadline) {
            Thread.sleep(20);
        }

        assertThat(connections.findMemberId(closingId)).isEmpty();
        sendMessage(bob, roomId, "남은 탭");
        assertReceives(remaining, content("남은 탭"));
    }

    @Test
    void 나가기가_롤백되면_계속_받는다() throws Exception {
        BlockingQueue<Map<?, ?>> aliceInbox = subscribe(connect(alice), roomId);

        transactionTemplate.executeWithoutResult(status -> {
            roomService.leave(alice, roomId);
            status.setRollbackOnly();
        });

        sendMessage(bob, roomId, "롤백 뒤");
        assertReceives(aliceInbox, content("롤백 뒤"));
    }

    @Test
    void 다시_초대되면_새로_구독해_받을_수_있다() throws Exception {
        roomService.leave(alice, roomId);
        roomService.invite(bob, roomId, new InviteRequest(List.of(alice)));

        BlockingQueue<Map<?, ?>> aliceInbox = subscribe(connect(alice), roomId);
        sendMessage(bob, roomId, "재입장");

        assertReceives(aliceInbox, content("재입장"));
    }

    // ---------- 도우미 ----------

    private Set<String> serverSessionIds(Long memberId) {
        return userRegistry.getUser(memberId.toString()).getSessions().stream()
                .map(SimpSession::getId).collect(Collectors.toSet());
    }

    /** STOMP 클라이언트가 만들지 않는 프레임을 그대로 보낸다. 첫 응답을 받은 뒤 다음 프레임을 보낸다. */
    private BlockingQueue<String> sendRawFrames(String... rawFrames) throws Exception {
        BlockingQueue<String> received = new LinkedBlockingQueue<>();
        WebSocketSession socket = new StandardWebSocketClient().execute(new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) {
                received.add(message.getPayload());
            }
        }, "ws://localhost:" + port + "/ws").get(RECEIVE_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        rawSockets.add(socket);
        for (int i = 0; i < rawFrames.length; i++) {
            if (i > 0) {
                assertThat(received.poll(RECEIVE_TIMEOUT_MS, TimeUnit.MILLISECONDS))
                        .startsWith("CONNECTED");
            }
            socket.sendMessage(new TextMessage(rawFrames[i]));
        }
        return received;
    }

    private String connectFrame() {
        return "CONNECT\naccept-version:1.2\nhost:localhost\nAuthorization:Bearer "
                + testLogin.accessToken(alice) + "\n\n\0";
    }

    private Long saveMember(String prefix) {
        String id = prefix + UUID.randomUUID().toString().substring(0, 8);
        return memberRepository.save(Member.createLocal(id, "pw", id + "@x.com", id)).getId();
    }

    private Long createGroupRoom() {
        TestRooms.acquaint(jdbc, alice, bob, carol);
        return roomService.createRoom(alice,
                new CreateRoomRequest(RoomType.GROUP, List.of(bob, carol), "합주방")).id();
    }

    private StompSession connect(Long memberId) throws Exception {
        return connect(testLogin.accessToken(memberId));
    }

    private StompSession connect(String token) throws Exception {
        StompHeaders headers = new StompHeaders();
        headers.add("Authorization", "Bearer " + token);
        StompSession session = stompClient.connectAsync("ws://localhost:" + port + "/ws",
                new WebSocketHttpHeaders(), headers, new StompSessionHandlerAdapter() {})
                .get(RECEIVE_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        sessions.add(session);
        return session;
    }

    /** 구독한 뒤 확인용 메시지가 실제로 도착할 때까지 기다린다. */
    private BlockingQueue<Map<?, ?>> subscribe(StompSession session, Long targetRoomId)
            throws Exception {
        BlockingQueue<Map<?, ?>> inbox = new LinkedBlockingQueue<>();
        session.subscribe(topic(targetRoomId), handler(inbox::add));
        String probe = UUID.randomUUID().toString();
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(RECEIVE_TIMEOUT_MS);
        while (System.nanoTime() < deadline) {
            messagingTemplate.convertAndSend(topic(targetRoomId), Map.of("probe", probe));
            Map<?, ?> frame = inbox.poll(100, TimeUnit.MILLISECONDS);
            if (frame != null && probe.equals(frame.get("probe"))) {
                return inbox;
            }
        }
        throw new AssertionError("구독이 반영되지 않았다: " + topic(targetRoomId));
    }

    private void sendMessage(Long senderId, Long targetRoomId, String content) {
        messageService.send(senderId, targetRoomId, message(content));
    }

    private static String topic(Long targetRoomId) {
        return "/topic/rooms." + targetRoomId;
    }

    private static Predicate<Map<?, ?>> content(String expected) {
        return frame -> expected.equals(frame.get("content"));
    }

    private static Predicate<Map<?, ?>> type(String expected) {
        return frame -> expected.equals(frame.get("type"));
    }

    /** 순서와 관계없이 조건에 맞는 프레임이 모두 도착해야 한다. */
    @SafeVarargs
    private static void assertReceives(BlockingQueue<Map<?, ?>> inbox,
            Predicate<Map<?, ?>>... expected) throws InterruptedException {
        List<Predicate<Map<?, ?>>> remaining = new ArrayList<>(List.of(expected));
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(RECEIVE_TIMEOUT_MS);
        while (!remaining.isEmpty()) {
            Map<?, ?> frame = inbox.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
            assertThat(frame).as("받지 못한 프레임이 %d개 있다", remaining.size()).isNotNull();
            remaining.removeIf(condition -> condition.test(frame));
        }
    }

    private void assertRejected(String expectedMessage) throws InterruptedException {
        Throwable failure = inboundFailures.poll(RECEIVE_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        assertThat(failure).as("서버가 요청을 거부해야 한다").isNotNull();
        assertThat(failure).hasStackTraceContaining(expectedMessage);
    }

    private static StompFrameHandler ignoringHandler() {
        return handler(frame -> { });
    }

    private static StompFrameHandler handler(Consumer<Map<?, ?>> consumer) {
        return new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Map.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                consumer.accept((Map<?, ?>) payload);
            }
        };
    }
}
