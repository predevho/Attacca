package com.back.global.security.auth.controller;

import com.back.global.common.ApiResponse;
import com.back.global.security.auth.dto.response.LoginSessionResponse;
import com.back.global.security.session.LoginSession;
import com.back.global.security.session.SessionStore;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 내가 로그인한 기기를 보고 끊는다. 규칙: DOMAIN-COMMON-STATUTE §4.2. */
@RestController
@RequestMapping("/api/members/me/sessions")
@RequiredArgsConstructor
public class LoginSessionController {

    private final SessionStore sessionStore;
    private final Clock clock;

    /** 지금 이 기기를 맨 앞에, 나머지는 최근에 쓴 순서로 준다. */
    @GetMapping
    public ApiResponse<List<LoginSessionResponse>> list(Authentication me) {
        String currentSid = (String) me.getDetails();
        return ApiResponse.success(sessionStore.findAll(memberId(me)).stream()
                .sorted(Comparator.comparing((LoginSession session) -> !session.sid().equals(currentSid))
                        .thenComparing(LoginSession::lastUsedAt, Comparator.reverseOrder())
                        .thenComparing(LoginSession::sid))
                .map(session -> LoginSessionResponse.of(session, currentSid, clock.getZone()))
                .toList());
    }

    /** 한 기기에서 로그아웃한다. 이미 끝났거나 내 기기가 아니면 아무 일도 하지 않고 똑같이 답한다. */
    @DeleteMapping("/{sid}")
    public ApiResponse<Void> logout(Authentication me, @PathVariable String sid) {
        sessionStore.revoke(sid, memberId(me));
        return ApiResponse.success();
    }

    /** 이 기기를 포함한 모든 기기에서 로그아웃한다. */
    @DeleteMapping
    public ApiResponse<Void> logoutAll(Authentication me) {
        sessionStore.revokeAll(memberId(me));
        return ApiResponse.success();
    }

    private static Long memberId(Authentication me) {
        return (Long) me.getPrincipal();
    }
}
