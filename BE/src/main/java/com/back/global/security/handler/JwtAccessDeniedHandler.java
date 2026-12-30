package com.back.global.security.handler;

import com.back.global.common.ApiResponse;
import com.back.global.exception.ErrorCode;
import com.back.global.security.AccessTokenAuthenticator;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** 인가 실패(403)를 ApiResponse JSON 으로 응답. */
@Component
@RequiredArgsConstructor
public class JwtAccessDeniedHandler implements AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
            AccessDeniedException accessDeniedException) throws IOException {
        response.setStatus(ErrorCode.FORBIDDEN.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        boolean onboarding = AccessTokenAuthenticator.isOnboarding(
                SecurityContextHolder.getContext().getAuthentication());
        objectMapper.writeValue(response.getWriter(), onboarding
                ? ApiResponse.error(ErrorCode.FORBIDDEN, "닉네임과 필수 약관 동의를 완료해 주세요.")
                : ApiResponse.error(ErrorCode.FORBIDDEN));
    }
}
