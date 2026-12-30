package com.back.global.security.session;

import java.time.Duration;
import java.time.Instant;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 로그인 유지 기간. {@code app.auth.session.*}. */
@ConfigurationProperties(prefix = "app.auth.session")
public record SessionProperties(Lifetime web) {

    /**
     * @param idle 이 기간 동안 재발급하지 않으면 끝난다
     * @param max 계속 써도 로그인한 때부터 이 기간이 지나면 끝난다
     */
    public record Lifetime(Duration idle, Duration max) {

        public Instant expiresAt(Instant loggedInAt, Instant now) {
            Instant byIdle = now.plus(idle);
            Instant byMax = loggedInAt.plus(max);
            return byIdle.isBefore(byMax) ? byIdle : byMax;
        }
    }

    public Lifetime of(ClientType clientType) {
        return switch (clientType) {
            case WEB -> web;
        };
    }
}
