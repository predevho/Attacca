package com.back.global.security.session;

import java.time.Instant;

/** 회원이 로그인해 둔 기기 하나. {@code lastUsedAt}은 재발급할 때만 바뀌어 실제보다 30분쯤 늦을 수 있다. */
public record LoginSession(String sid, String device, ClientType clientType, Instant loggedInAt,
        Instant lastUsedAt) {
}
