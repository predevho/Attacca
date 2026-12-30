package com.back.global.security.auth.controller;

import com.back.global.common.ApiResponse;
import com.back.global.security.auth.dto.request.ReissueRequest;
import com.back.global.security.auth.dto.response.TokenResponse;
import com.back.global.security.token.TokenIssuer;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** refresh 재발급과 로그아웃. */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final TokenIssuer tokenIssuer;

    @PostMapping("/reissue")
    public ApiResponse<TokenResponse> reissue(@RequestBody ReissueRequest request) {
        return ApiResponse.success(TokenResponse.from(tokenIssuer.reissue(request.refreshSession())));
    }

    /** 이미 끝난 세션이나 알아볼 수 없는 토큰도 성공으로 답한다. 저장소에 닿지 못했을 때만 실패다. */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestBody ReissueRequest request) {
        tokenIssuer.logout(request.refreshSession());
        return ApiResponse.success();
    }
}
