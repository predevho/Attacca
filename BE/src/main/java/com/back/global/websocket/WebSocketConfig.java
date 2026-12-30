package com.back.global.websocket;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

/**
 * STOMP 설정. 엔드포인트 /ws, 서버가 받는 주소 /app, 구독 주소 /topic.
 *
 * <p>/topic은 RabbitMQ가 맡는다. 회원이 어느 서버에 붙어 있든, 배포로 두 버전이 함께 떠 있든 메시지가 서로 전달된다.
 * RabbitMQ와 끊기면 브라우저 연결도 끊기고, 화면은 다시 연결하면서 놓친 메시지를 조회한다.
 */
@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final StompAuthChannelInterceptor authChannelInterceptor;
    private final ChatDeliveryInterceptor deliveryInterceptor;
    private final StompConnections connections;
    private final ChatBrokerProperties broker;

    /**
     * WS 핸드셰이크를 허용할 origin. 쉼표로 여러 개.
     *
     * <p>기본값은 로컬 개발 주소뿐이다. 예전에는 `*`였는데, 채팅은 REST와 달리 브라우저가
     * BE에 직접 연결하므로(BFF를 거치지 않는다) 이 값이 실제 접근 통제 역할을 한다.
     * 운영에서는 반드시 FE origin으로 좁힌다 — {@code WS_ALLOWED_ORIGINS=https://example.com}.
     */
    @Value("${app.ws.allowed-origins:http://localhost:3000,http://localhost:3001}")
    private String[] allowedOrigins;

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOriginPatterns(allowedOrigins);
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
        registration.addDecoratorFactory(connections);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableStompBrokerRelay("/topic")
                .setRelayHost(broker.host()).setRelayPort(broker.port()).setVirtualHost("/")
                .setSystemLogin(broker.username()).setSystemPasscode(broker.password())
                .setClientLogin(broker.username()).setClientPasscode(broker.password());
        registry.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(authChannelInterceptor);
    }

    @Override
    public void configureClientOutboundChannel(ChannelRegistration registration) {
        registration.interceptors(deliveryInterceptor);
    }
}
