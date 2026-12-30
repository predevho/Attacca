package com.back.global.security.auth.dto.response;

import com.back.global.security.session.ClientType;
import com.back.global.security.session.LoginSession;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** 로그인한 기기. {@code id}만으로는 로그인할 수 없으므로 화면에 주어도 된다. */
public record LoginSessionResponse(String id, String device, ClientType clientType,
        LocalDateTime loggedInAt, LocalDateTime lastUsedAt, boolean current) {

    public static LoginSessionResponse of(LoginSession session, String currentSid, ZoneId zone) {
        return new LoginSessionResponse(session.sid(), session.device(), session.clientType(),
                LocalDateTime.ofInstant(session.loggedInAt(), zone),
                LocalDateTime.ofInstant(session.lastUsedAt(), zone),
                session.sid().equals(currentSid));
    }
}
