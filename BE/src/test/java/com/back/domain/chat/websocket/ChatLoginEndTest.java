package com.back.domain.chat.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import com.back.domain.chat.dto.request.CreateRoomRequest;
import com.back.domain.chat.entity.RoomType;
import com.back.domain.chat.service.ChatRoomService;
import com.back.domain.member.dto.request.ChangePasswordRequest;
import com.back.domain.member.dto.request.WithdrawalRequest;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberPasswordService;
import com.back.domain.member.service.MemberWithdrawalService;
import com.back.global.exception.BusinessException;
import com.back.global.security.jwt.JwtProvider;
import com.back.global.security.session.SessionChecker;
import com.back.global.security.session.SessionChecker.Result;
import com.back.global.security.token.IssuedTokens;
import com.back.global.security.token.TokenIssuer;
import com.back.global.websocket.StompConnections;
import com.back.support.TestLogin;
import com.back.support.TestRooms;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/** 로그인이 끝나면 이미 열려 있던 채팅도 끊긴다. 실제 소켓과 실제 Redis 신호로 확인한다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ChatLoginEndTest {

    private static final long TIMEOUT_MS = 5_000;

    /** 연결 하나가 받은 프레임과 끊긴 사유. */
    private record Tab(WebSocketSession socket, BlockingQueue<String> frames,
            CompletableFuture<CloseStatus> closed) {

        void send(String frame) throws Exception {
            socket.sendMessage(new TextMessage(frame + "\0"));
        }

        String nextFrame() throws Exception {
            return frames.poll(TIMEOUT_MS, TimeUnit.MILLISECONDS);
        }

        int closeCode() throws Exception {
            return closed.get(TIMEOUT_MS, TimeUnit.MILLISECONDS).getCode();
        }
    }

    @LocalServerPort int port;
    @Autowired TokenIssuer tokenIssuer;
    @Autowired TestLogin testLogin;
    @Autowired JwtProvider jwt;
    @Autowired MemberRepository members;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired MemberPasswordService passwordService;
    @Autowired MemberWithdrawalService withdrawals;
    @Autowired ChatRoomService roomService;
    @Autowired JdbcTemplate jdbc;
    @Autowired SimpMessagingTemplate messagingTemplate;
    @Autowired StringRedisTemplate redis;
    @Autowired SessionChecker sessionChecker;
    @Autowired StompConnections connections;

    private final List<Tab> tabs = new ArrayList<>();
    private Long alice;
    private Long bob;
    private Long roomId;

    @BeforeEach
    void setUp() {
        alice = save();
        bob = save();
        TestRooms.acquaint(jdbc, alice, bob);
        roomId = roomService.createRoom(alice,
                new CreateRoomRequest(RoomType.GROUP, List.of(bob), "합주방")).id();
    }

    @AfterEach
    void closeAll() throws Exception {
        for (Tab tab : tabs) {
            tab.socket().close();
        }
    }

    @Test
    void 한_기기에서_로그아웃하면_그_기기의_모든_탭만_끊긴다() throws Exception {
        IssuedTokens phone = tokenIssuer.issue(alice, null);
        IssuedTokens laptop = tokenIssuer.issue(alice, null);
        Tab phoneTab1 = connect(phone.accessToken());
        Tab phoneTab2 = connect(phone.accessToken());
        Tab laptopTab = connectAndSubscribe(laptop.accessToken());

        tokenIssuer.logout(phone.refreshToken());

        assertThat(phoneTab1.closeCode()).isEqualTo(4001);
        assertThat(phoneTab2.closeCode()).isEqualTo(4001);
        assertThat(laptopTab.closed()).isNotDone();
        assertStillWorks(laptopTab, roomId);
    }

    @Test
    void 비밀번호를_바꾸면_모든_기기의_채팅이_끊긴다() throws Exception {
        Tab phone = connect(testLogin.accessToken(alice));
        Tab laptop = connect(testLogin.accessToken(alice));

        passwordService.change(alice, new ChangePasswordRequest("oldpassword", "newpassword"), null);

        assertThat(phone.closeCode()).isEqualTo(4001);
        assertThat(laptop.closeCode()).isEqualTo(4001);
    }

    @Test
    void 탈퇴를_신청하면_채팅이_끊긴다() throws Exception {
        Tab tab = connect(testLogin.accessToken(alice));

        withdrawals.request(alice, new WithdrawalRequest("oldpassword", null));

        assertThat(tab.closeCode()).isEqualTo(4001);
    }

    @Test
    void 훔친_옛_refresh가_다시_오면_그_로그인의_채팅도_끊긴다() throws Exception {
        IssuedTokens first = tokenIssuer.issue(alice, null);
        Tab tab = connect(first.accessToken());
        tokenIssuer.reissue(tokenIssuer.reissue(first.refreshToken()).refreshToken());

        try {
            tokenIssuer.reissue(first.refreshToken());
        } catch (BusinessException expected) {
            // 옛 토큰은 거절되고 로그인이 끝난다
        }

        assertThat(tab.closeCode()).isEqualTo(4001);
    }

    @Test
    void 끝난_로그인으로는_다시_연결할_수_없다() throws Exception {
        IssuedTokens login = tokenIssuer.issue(alice, null);
        tokenIssuer.logout(login.refreshToken());

        assertThat(open(login.accessToken()).nextFrame()).startsWith("ERROR");
        assertThat(open(login.refreshToken()).nextFrame()).startsWith("ERROR");
        Long signingUp = members.save(Member.createSocial(unique() + "@test.com", unique())).getId();
        assertThat(open(jwt.createOnboardingTicket(signingUp)).nextFrame()).startsWith("ERROR");
    }

    @Test
    void 연결한_뒤_다른_로그인으로_또_CONNECT하면_거절된다() throws Exception {
        Tab tab = connect(testLogin.accessToken(alice));

        tab.send("CONNECT\naccept-version:1.2\nhost:localhost\nAuthorization:Bearer "
                + testLogin.accessToken(save()) + "\n\n");

        assertThat(tab.nextFrame()).startsWith("ERROR");
    }

    @Test
    void 신호_없이_저절로_끝난_로그인은_주기_점검이_찾아_끊는다() throws Exception {
        String ended = testLogin.accessToken(alice);
        Tab endedTab = connect(ended);
        Tab aliveTab = connect(testLogin.accessToken(alice));
        redis.delete("auth:session:" + jwt.parse(ended).get("sid", String.class));
        assertThat(endedTab.closed()).isNotDone();

        connections.closeEnded((memberId, sid) -> sessionChecker.check(sid, memberId)
                == Result.ENDED);

        assertThat(endedTab.closeCode()).isEqualTo(4001);
        assertThat(aliveTab.closed()).isNotDone();
    }

    @Test
    void Redis에_물어볼_수_없으면_연결을_유지한다() throws Exception {
        Tab tab = connectAndSubscribe(testLogin.accessToken(alice));

        connections.closeEnded((memberId, sid) -> false);

        assertStillWorks(tab, roomId);
    }

    @Test
    void 로그아웃한_탭에는_그_뒤의_메시지가_가지_않는다() throws Exception {
        IssuedTokens login = tokenIssuer.issue(alice, null);
        Tab tab = connectAndSubscribe(login.accessToken());
        assertStillWorks(tab, roomId);

        tokenIssuer.logout(login.refreshToken());
        assertThat(tab.closeCode()).isEqualTo(4001);
        tab.frames().clear();
        messagingTemplate.convertAndSend("/topic/rooms." + roomId, Map.of("content", "비밀"));

        assertThat(tab.frames().poll(300, TimeUnit.MILLISECONDS)).isNull();
    }

    /** 같은 방의 다른 회원과 입력 중 신호를 주고받는다. 자기가 보낸 신호는 자기에게 돌아오지 않는다. */
    private void assertStillWorks(Tab tab, Long roomId) throws Exception {
        Tab peer = connectAndSubscribe(testLogin.accessToken(bob));
        assertDelivered(tab, peer, roomId);
        assertDelivered(peer, tab, roomId);
    }

    /** 구독이 아직 반영되지 않았을 수 있어 닿을 때까지 다시 보낸다. */
    private static void assertDelivered(Tab from, Tab to, Long roomId) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < end) {
            from.send("SEND\ndestination:/app/rooms/" + roomId + "/typing\n\n");
            String frame = to.frames().poll(200, TimeUnit.MILLISECONDS);
            while (frame != null) {
                if (frame.contains("TYPING")) {
                    return;
                }
                frame = to.frames().poll(200, TimeUnit.MILLISECONDS);
            }
        }
        throw new AssertionError("보낸 신호가 상대에게 닿아야 한다");
    }

    private Tab connectAndSubscribe(String token) throws Exception {
        Tab tab = connect(token);
        tab.send("SUBSCRIBE\nid:0\ndestination:/topic/rooms." + roomId + "\n\n");
        return tab;
    }

    private Tab connect(String token) throws Exception {
        Tab tab = open(token);
        assertThat(tab.nextFrame()).startsWith("CONNECTED");
        return tab;
    }

    private Tab open(String token) throws Exception {
        BlockingQueue<String> frames = new LinkedBlockingQueue<>();
        CompletableFuture<CloseStatus> closed = new CompletableFuture<>();
        WebSocketSession socket = new StandardWebSocketClient().execute(new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) {
                frames.add(message.getPayload());
            }

            @Override
            public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
                closed.complete(status);
            }
        }, "ws://localhost:" + port + "/ws").get(TIMEOUT_MS, TimeUnit.MILLISECONDS);
        Tab tab = new Tab(socket, frames, closed);
        tabs.add(tab);
        tab.send("CONNECT\naccept-version:1.2\nhost:localhost\nAuthorization:Bearer " + token + "\n\n");
        return tab;
    }

    private Long save() {
        return members.save(Member.createLocal(unique(), passwordEncoder.encode("oldpassword"),
                unique() + "@test.com", unique())).getId();
    }

    private static String unique() {
        return "c" + UUID.randomUUID().toString().substring(0, 12);
    }
}
