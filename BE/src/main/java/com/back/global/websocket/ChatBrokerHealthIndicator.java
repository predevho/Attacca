package com.back.global.websocket;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.broker.BrokerAvailabilityEvent;
import org.springframework.stereotype.Component;

/** RabbitMQ와 이어져 있는지를 헬스체크에 더한다. 채팅이 안 되는 새 버전으로 배포가 전환되지 않게 한다. */
@Component
public class ChatBrokerHealthIndicator implements HealthIndicator {

    private volatile boolean available;

    @EventListener
    public void onChange(BrokerAvailabilityEvent event) {
        available = event.isBrokerAvailable();
    }

    @Override
    public Health health() {
        return (available ? Health.up() : Health.down()).build();
    }
}
