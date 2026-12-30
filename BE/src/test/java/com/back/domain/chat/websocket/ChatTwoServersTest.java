package com.back.domain.chat.websocket;

import static com.back.support.TestMessages.message;
import static org.assertj.core.api.Assertions.assertThat;

import com.back.AttaccaApplication;
import com.back.domain.chat.dto.request.CreateRoomRequest;
import com.back.domain.chat.entity.RoomType;
import com.back.domain.chat.service.ChatMessageService;
import com.back.domain.chat.service.ChatRoomService;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.global.websocket.PresenceRegistry;
import com.back.support.TestLogin;
import com.back.support.TestRabbit;
import com.back.support.TestRooms;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

/** 배포로 두 서버가 함께 떠 있을 때 앨리스는 이 서버, 밥은 다른 서버에 붙어 대화한다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ChatTwoServersTest {

    private static final long TIMEOUT_MS = 5_000;

    @LocalServerPort int port;
    @Autowired ChatRoomService roomService;
    @Autowired ChatMessageService messageService;
    @Autowired MemberRepository members;
    @Autowired PresenceRegistry presence;
    @Autowired TestLogin testLogin;
    @Autowired JdbcTemplate jdbc;

    private final BlockingQueue<Map<?, ?>> aliceInbox = new LinkedBlockingQueue<>();
    private final BlockingQueue<Map<?, ?>> bobInbox = new LinkedBlockingQueue<>();
    private ConfigurableApplicationContext other;
    private int otherPort;
    private Long alice;
    private Long bob;
    private Long roomId;

    @BeforeEach
    void setUp() {
        other = new SpringApplicationBuilder(AttaccaApplication.class).profiles("test").run("--server.port=0");
        otherPort = other.getEnvironment().getRequiredProperty("local.server.port", Integer.class);
        alice = saveMember("alice");
        bob = saveMember("bob");
        TestRooms.acquaint(jdbc, alice, bob);
        roomId = roomService.createRoom(alice, new CreateRoomRequest(RoomType.GROUP, List.of(bob), "합주방")).id();
    }

    @AfterEach
    void tearDown() {
        other.close();
    }

    @Test
    void 서로_다른_서버에_붙어도_메시지와_입력_중과_접속_상태를_주고받는다() throws Exception {
        StompSession aliceSession = join(port, alice, aliceInbox);
        StompSession bobSession = join(otherPort, bob, bobInbox);
        assertReceives(aliceInbox, frame -> "PRESENCE".equals(frame.get("type")) && isId(frame.get("memberId"), bob));

        messageService.send(alice, roomId, message("이 서버에서"));
        assertReceives(bobInbox, frame -> "이 서버에서".equals(frame.get("content")));
        other.getBean(ChatMessageService.class).send(bob, roomId, message("다른 서버에서"));
        assertReceives(aliceInbox, frame -> "다른 서버에서".equals(frame.get("content")));

        aliceSession.send("/app/rooms/" + roomId + "/typing", Map.of());
        assertReceives(bobInbox, frame -> "TYPING".equals(frame.get("type")) && isId(frame.get("senderId"), alice));

        assertThat(presence.isOnline(bob)).isTrue();
        bobSession.disconnect();
        assertEventually(() -> !presence.isOnline(bob));
    }

    @Test
    void RabbitMQ와_끊기면_브라우저_연결도_끊기고_다시_연결하면_이어서_받는다() throws Exception {
        StompSession before = join(port, alice, aliceInbox);

        TestRabbit.ctl("close_all_connections", "시험");

        assertEventually(() -> !before.isConnected());
        aliceInbox.clear();
        // 서버는 5초마다 RabbitMQ에 다시 연결한다.
        assertEventually(() -> {
            try {
                join(port, alice, aliceInbox);
                return true;
            } catch (Exception | AssertionError e) {
                return false;
            }
        });
        messageService.send(bob, roomId, message("다시 이어짐"));
        assertReceives(aliceInbox, frame -> "다시 이어짐".equals(frame.get("content")));
    }

    /** 방에 들어가 구독이 RabbitMQ까지 닿은 것을 확인하고 돌려준다. */
    private StompSession join(int serverPort, Long memberId, BlockingQueue<Map<?, ?>> inbox) throws Exception {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new MappingJackson2MessageConverter());
        StompHeaders login = new StompHeaders();
        login.add("Authorization", "Bearer " + testLogin.accessToken(memberId));
        StompSession session = client.connectAsync("ws://localhost:" + serverPort + "/ws", new WebSocketHttpHeaders(),
                login, new StompSessionHandlerAdapter() { }).get(TIMEOUT_MS, TimeUnit.MILLISECONDS);
        session.subscribe("/topic/rooms." + roomId, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Map.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                inbox.add((Map<?, ?>) payload);
            }
        });
        String binding = "rooms." + roomId;
        int expected = inbox == bobInbox ? 2 : 1;
        assertEventually(() -> TestRabbit.ctl("list_bindings", "routing_key").lines()
                .filter(binding::equals).count() >= expected);
        return session;
    }

    private Long saveMember(String prefix) {
        String id = prefix + UUID.randomUUID().toString().substring(0, 8);
        return members.save(Member.createLocal(id, "pw", id + "@x.com", id)).getId();
    }

    private static boolean isId(Object value, Long memberId) {
        return value instanceof Number number && number.longValue() == memberId;
    }

    private static void assertReceives(BlockingQueue<Map<?, ?>> inbox, Predicate<Map<?, ?>> expected)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TIMEOUT_MS);
        Map<?, ?> frame;
        do {
            frame = inbox.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
            assertThat(frame).as("기다리던 프레임이 오지 않았다").isNotNull();
        } while (!expected.test(frame));
    }

    private static void assertEventually(Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (!condition.call()) {
            assertThat(System.nanoTime()).as("제때 이루어지지 않았다").isLessThan(deadline);
            Thread.sleep(100);
        }
    }
}
