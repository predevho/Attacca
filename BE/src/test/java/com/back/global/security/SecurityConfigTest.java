package com.back.global.security;

import java.time.Clock;
import java.time.Instant;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.global.security.handler.JwtAccessDeniedHandler;
import com.back.global.security.handler.JwtAuthenticationEntryPoint;
import com.back.global.security.jwt.JwtProperties;
import com.back.global.security.jwt.JwtProvider;
import com.back.global.security.session.SessionChecker;
import com.back.global.security.session.SessionChecker.Result;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// 인가 규칙 자체를 검증하는 슬라이스 테스트. 실제 도메인 컨트롤러(서비스/JPA 의존)를 끌어오지 않도록
// 이 테스트 전용 TestController 로 스캔 범위를 한정한다.
@WebMvcTest(controllers = SecurityConfigTest.TestController.class)
@Import({SecurityConfig.class,
        JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class,
        SecurityConfigTest.TestBeans.class,
        SecurityConfigTest.TestController.class})
class SecurityConfigTest {

    private static final long USER = 1L;
    private static final long ADMIN = 2L;
    private static final long SIGNING_UP = 3L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @Test
    void noToken_returns401() throws Exception {
        mockMvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.resultCode").value("401-01"));
    }

    @Test
    void validUserToken_returns200() throws Exception {
        String token = jwtProvider.createAccessToken(1L, "sid", Instant.MAX);
        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void userToken_onAdminPath_returns403() throws Exception {
        String token = jwtProvider.createAccessToken(1L, "sid", Instant.MAX);
        for (String path : new String[] {"/api/admin/ping", "/api/v1/admin/ping"}) {
            mockMvc.perform(get(path).header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error.resultCode").value("403-01"));
        }
    }

    @Test
    void adminToken_onAdminPath_returns200() throws Exception {
        String token = jwtProvider.createAccessToken(ADMIN, "sid", Instant.MAX);
        mockMvc.perform(get("/api/admin/ping").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void 가입을_마치지_않은_회원은_가입_완료에_필요한_API만_쓴다() throws Exception {
        String ticket = "Bearer " + jwtProvider.createOnboardingTicket(SIGNING_UP);

        mockMvc.perform(get("/api/me").header("Authorization", ticket))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.message").value("닉네임과 필수 약관 동의를 완료해 주세요."));
        mockMvc.perform(get("/api/admin/ping").header("Authorization", ticket))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/members/me").header("Authorization", ticket))
                .andExpect(status().isForbidden());
        // 이 슬라이스에는 실제 컨트롤러가 없어 인가를 통과하면 404가 된다.
        mockMvc.perform(get("/api/members/me").header("Authorization", ticket))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/members/me/onboarding").header("Authorization", ticket))
                .andExpect(status().isNotFound());
    }

    @Test
    void 가입을_마친_회원은_가입_완료를_다시_부를_수_없다() throws Exception {
        String token = jwtProvider.createAccessToken(USER, "sid", Instant.MAX);

        mockMvc.perform(post("/api/members/me/onboarding").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void tamperedToken_returns401WithSignatureCode() throws Exception {
        JwtProvider other = new JwtProvider(new JwtProperties("another-secret-key-long-enough-for-hs256-9876543210", 1800000L), Clock.systemUTC());
        String token = other.createAccessToken(1L, "sid", Instant.MAX);
        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.resultCode").value("401-03"));
    }

    @TestConfiguration
    static class TestBeans {
        @Bean
        JwtProperties jwtProperties() {
            return new JwtProperties("test-secret-key-that-is-long-enough-for-hs256-0123456789", 1800000L);
        }

        @Bean
        JwtProvider jwtProvider(JwtProperties props) {
            return new JwtProvider(props, Clock.systemUTC());
        }

        // 로그인 상태 판정은 AccessTokenAuthenticatorTest가 맡는다. 여기서는 모두 로그인된 것으로 둔다.
        @Bean
        AccessTokenAuthenticator accessTokenAuthenticator(JwtProvider jwtProvider) {
            SessionChecker sessions = mock(SessionChecker.class);
            given(sessions.check(any(), any())).willReturn(Result.ALIVE);
            Map<Long, MemberAccess> members = Map.of(
                    USER, new MemberAccess(Role.USER, true),
                    ADMIN, new MemberAccess(Role.ADMIN, true),
                    SIGNING_UP, new MemberAccess(Role.USER, false));
            return new AccessTokenAuthenticator(jwtProvider, sessions,
                    id -> Optional.ofNullable(members.get(id)));
        }
    }

    @RestController
    static class TestController {
        @GetMapping("/api/me")
        public String me() {
            return "me";
        }

        @GetMapping({"/api/admin/ping", "/api/v1/admin/ping"})
        public String adminPing() {
            return "pong";
        }
    }
}
