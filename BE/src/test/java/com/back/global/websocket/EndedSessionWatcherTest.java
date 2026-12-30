package com.back.global.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.security.session.SessionChecker;
import com.back.global.security.session.SessionChecker.Result;
import com.back.global.security.session.SessionStore;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.TestSocketUtils;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

/** 서버 여러 대와 Redis 장애. Redis를 멈추므로 다른 테스트와 나눠 쓰지 않는다. */
class EndedSessionWatcherTest {

    private static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);
    /** 껐다 켜도 주소가 같아야 한다. */
    private static final int PORT = TestSocketUtils.findAvailableTcpPort();
    private static LettuceConnectionFactory redisConnections;
    private static StringRedisTemplate redis;

    /** 서버 한 대의 채팅 연결과 감시자. */
    private record Server(StompConnections connections, SessionChecker checker, EndedSessionWatcher watcher) {

        WebSocketSession connect(String socketId, Long memberId, String sid) throws Exception {
            WebSocketSession socket = mock(WebSocketSession.class);
            given(socket.getId()).willReturn(socketId);
            connections.decorate(mock(WebSocketHandler.class)).afterConnectionEstablished(socket);
            connections.register(socketId, memberId, sid);
            return socket;
        }
    }

    private final List<Server> servers = new ArrayList<>();

    @BeforeAll
    static void startRedis() {
        REDIS.setPortBindings(List.of(PORT + ":6379"));
        REDIS.start();
        redisConnections = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration(REDIS.getHost(), PORT),
                LettuceClientConfiguration.builder().commandTimeout(Duration.ofSeconds(1)).build());
        redisConnections.start();
        redis = new StringRedisTemplate(redisConnections);
    }

    @AfterAll
    static void stopRedis() {
        redisConnections.destroy();
        REDIS.stop();
    }

    @AfterEach
    void stopServers() throws Exception {
        for (Server server : servers) {
            server.watcher().stop();
        }
    }

    @Test
    void 어느_서버에_연결돼_있어도_끊고_다른_로그인은_그대로_둔다() throws Exception {
        Server first = server();
        Server second = server();
        first.watcher().watch();
        second.watcher().watch();
        WebSocketSession onFirst = first.connect("a", 1L, "ended");
        WebSocketSession onSecond = second.connect("b", 1L, "ended");
        WebSocketSession other = second.connect("c", 1L, "other");

        publish("ended");
        publish("ended"); // 같은 신호가 두 번 와도 한 번만 끊는다

        verify(onFirst, timeout(3000).times(1)).close(StompConnections.LOGIN_ENDED);
        verify(onSecond, timeout(3000).times(1)).close(StompConnections.LOGIN_ENDED);
        verify(other, never()).close(any());
        assertThat(second.connections().findMemberId("c")).contains(1L);
    }

    @Test
    void 켜질_때_Redis가_멈춰_있어도_기동하고_살아나면_듣는다() throws Exception {
        Server server = server();
        WebSocketSession socket = server.connect("a", 1L, "ended");
        var docker = REDIS.getDockerClient();
        docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        try {
            server.watcher().watch();
        } finally {
            docker.unpauseContainerCmd(REDIS.getContainerId()).exec();
        }

        server.watcher().watch();
        publish("ended");

        verify(socket, timeout(5000)).close(StompConnections.LOGIN_ENDED);
    }

    @Test
    void 듣던_연결이_끊겨도_스스로_다시_듣는다() throws Exception {
        Server server = server();
        server.watcher().watch();
        WebSocketSession socket = server.connect("a", 1L, "ended");
        REDIS.execInContainer("redis-cli", "CLIENT", "KILL", "TYPE", "pubsub");

        long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
        while (listeners() == 0 && System.nanoTime() < deadline) {
            Thread.sleep(100);
        }
        publish("ended");

        verify(socket, timeout(3000)).close(StompConnections.LOGIN_ENDED);
    }

    @Test
    void 오래_꺼졌다_켜져도_다음_점검에서_다시_듣는다() throws Exception {
        Server server = server();
        server.watcher().watch();
        WebSocketSession socket = server.connect("a", 1L, "ended");
        var docker = REDIS.getDockerClient();
        docker.stopContainerCmd(REDIS.getContainerId()).withTimeout(1).exec();
        try {
            Thread.sleep(8_000); // 스스로 다시 잇기를 포기할 때까지
            server.watcher().watch(); // 꺼져 있을 때의 점검도 멈추지 않는다
        } finally {
            docker.startContainerCmd(REDIS.getContainerId()).exec();
        }

        long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
        while (System.nanoTime() < deadline) {
            server.watcher().watch();
            if (listeners() > 0) {
                break;
            }
            Thread.sleep(200);
        }
        publish("ended");

        verify(socket, timeout(3000)).close(StompConnections.LOGIN_ENDED);
    }

    @Test
    void 하나를_확인하지_못해도_나머지에서_끝난_로그인을_찾아_끊는다() throws Exception {
        Server server = server();
        List<WebSocketSession> ended = new ArrayList<>();
        // 어느 순서로 확인하더라도 오류 뒤에 확인하는 것이 있도록 섞는다.
        for (int i = 0; i < 10; i++) {
            server.connect("broken" + i, 1L, "broken" + i);
            given(server.checker().check("broken" + i, 1L))
                    .willThrow(new BusinessException(ErrorCode.TOKEN_STORE_UNAVAILABLE));
            ended.add(server.connect("ended" + i, 1L, "ended" + i));
            given(server.checker().check("ended" + i, 1L)).willReturn(Result.ENDED);
        }

        server.watcher().closeEnded();

        for (WebSocketSession socket : ended) {
            verify(socket, timeout(3000)).close(StompConnections.LOGIN_ENDED);
        }
        assertThat(server.connections().findMemberId("broken0")).contains(1L);
    }

    @Test
    void 한_번_정한_주인은_바꿀_수_없고_끊는_중인_연결은_다시_등록할_수_없다() throws Exception {
        Server server = server();
        server.connect("a", 1L, "sid");

        assertThat(server.connections().register("a", 2L, "other")).isFalse();
        assertThat(server.connections().findMemberId("a")).contains(1L);

        server.connections().close("sid");
        assertThat(server.connections().register("a", 1L, "new")).isFalse();
        assertThat(server.connections().findMemberId("a")).isEmpty();
    }

    @Test
    void 확인할_수_없으면_끊지_않는다() throws Exception {
        Server server = server();
        WebSocketSession socket = server.connect("a", 1L, "sid");

        given(server.checker().check("sid", 1L)).willReturn(Result.UNKNOWN);
        server.watcher().closeEnded();
        given(server.checker().check("sid", 1L))
                .willThrow(new BusinessException(ErrorCode.TOKEN_STORE_UNAVAILABLE));
        server.watcher().closeEnded();

        assertThat(server.connections().findMemberId("a")).contains(1L);
        verify(socket, never()).close(any());
    }

    private Server server() {
        StompConnections connections = new StompConnections();
        SessionChecker checker = mock(SessionChecker.class);
        given(checker.check(any(), any())).willReturn(Result.ALIVE);
        Server server = new Server(connections, checker,
                new EndedSessionWatcher(connections, checker, redisConnections));
        servers.add(server);
        return server;
    }

    private static long listeners() {
        try {
            return publish("nobody");
        } catch (DataAccessException e) {
            return 0; // 아직 켜지는 중이다
        }
    }

    private static Long publish(String sid) {
        return redis.convertAndSend(SessionStore.ENDED_CHANNEL, sid);
    }
}
