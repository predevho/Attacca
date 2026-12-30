package com.back.global.websocket;

import com.back.global.exception.BusinessException;
import com.back.global.security.session.SessionChecker;
import com.back.global.security.session.SessionChecker.Result;
import com.back.global.security.session.SessionStore;
import jakarta.annotation.PreDestroy;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.backoff.BackOff;
import org.springframework.util.backoff.FixedBackOff;

/**
 * 로그인이 끝나면 그 로그인으로 열린 채팅 연결을 끊는다.
 *
 * <p>세션 저장소가 보내는 신호를 모든 서버가 듣고, 연결을 가진 서버가 끊는다. 신호를 놓쳤거나 세션이 기간이 지나
 * 저절로 끝난 경우를 위해 1분마다 직접 확인한다. Redis에 닿지 못하면 연결을 유지한다.
 */
@Slf4j
@Component
public class EndedSessionWatcher {

    /**
     * 듣던 연결이 끊기면 1초 간격으로 다섯 번 다시 잇는다. 그래도 안 되면 멈추고 1분 점검이 새로 시작한다.
     * 끝없이 다시 잇게 두면 수신기가 같은 스레드에서 자신을 거듭 불러, 장애가 길 때 스택이 넘친다.
     */
    private static final BackOff RECOVERY = new FixedBackOff(1_000, 5);

    private final StompConnections connections;
    private final SessionChecker sessionChecker;
    private final RedisConnectionFactory redis;
    private final RedisMessageListenerContainer signals = new RedisMessageListenerContainer();

    public EndedSessionWatcher(StompConnections connections, SessionChecker sessionChecker,
            RedisConnectionFactory redis) {
        this.connections = connections;
        this.sessionChecker = sessionChecker;
        this.redis = redis;
        signals.setConnectionFactory(redis);
        signals.setRecoveryBackoff(RECOVERY);
        signals.addMessageListener(
                (message, pattern) -> connections.close(new String(message.getBody(), StandardCharsets.UTF_8)),
                new ChannelTopic(SessionStore.ENDED_CHANNEL));
        signals.afterPropertiesSet();
    }

    /** 기동 직후 한 번, 그 뒤로 1분마다. 기동할 때 Redis가 꺼져 있어도 서버는 뜨고 여기서 다시 듣기 시작한다. */
    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
    void watch() {
        listen();
        closeEnded();
    }

    private void listen() {
        if (signals.isListening()) {
            return;
        }
        // 닿지 않는데 시작하면 수신기가 이 스레드를 붙잡는다. 먼저 확인한다.
        try (RedisConnection connection = redis.getConnection()) {
            connection.ping();
            signals.stop();
            signals.start();
        } catch (RuntimeException e) {
            log.warn("로그인 종료 신호를 듣지 못하고 있습니다. 1분 뒤 다시 시도합니다.", e);
        }
    }

    void closeEnded() {
        connections.closeEnded(this::isEnded);
    }

    /** 하나를 확인하지 못해도 나머지는 계속 확인한다. */
    private boolean isEnded(Long memberId, String sid) {
        try {
            return sessionChecker.check(sid, memberId) == Result.ENDED;
        } catch (BusinessException e) {
            log.warn("채팅 연결의 로그인 상태를 확인하지 못했습니다. memberId={}, 원인={}", memberId, e.toString());
            return false;
        }
    }

    @PreDestroy
    void stop() throws Exception {
        signals.destroy();
    }
}
