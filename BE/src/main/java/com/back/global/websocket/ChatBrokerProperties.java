package com.back.global.websocket;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 서버들이 채팅을 서로 전달하는 RabbitMQ의 STOMP 주소와 계정. */
@ConfigurationProperties(prefix = "app.chat-broker")
public record ChatBrokerProperties(String host, int port, String username, String password) {
}
