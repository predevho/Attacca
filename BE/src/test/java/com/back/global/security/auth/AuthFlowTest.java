package com.back.global.security.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** 로그인 → 재발급 → 로그아웃을 HTTP로 이어서 확인한다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthFlowTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper json;
    @Autowired MemberRepository memberRepository;
    @Autowired PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        memberRepository.save(Member.createLocal(
                "flowuser", passwordEncoder.encode("goodpassword"), "flow@attacca.com", "흐름"));
    }

    @Test
    void 로그인하고_재발급하고_로그아웃한다() throws Exception {
        JsonNode login = data(send("/api/auth/login", Map.of("loginId", "flowuser", "password", "goodpassword")));
        assertThat(login.get("refreshExpiresIn").asLong()).isEqualTo(7 * 24 * 60 * 60);

        JsonNode reissued = data(reissue(login.get("refreshSession").asText()));
        assertThat(reissued.get("refreshExpiresIn").asLong()).isPositive();
        String refresh = reissued.get("refreshSession").asText();
        mockMvc.perform(get("/api/members/me")
                        .header("Authorization", "Bearer " + reissued.get("accessToken").asText()))
                .andExpect(status().isOk());

        // 방금 바뀐 직전 토큰은 access만 받는다. 브라우저는 새 refresh를 그대로 두어야 한다.
        reissue(login.get("refreshSession").asText()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshSession").isEmpty());

        send("/api/auth/logout", Map.of("refreshSession", refresh)).andExpect(status().isOk());
        reissue(refresh).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("REVOKED_TOKEN"));
    }

    @Test
    void refresh로는_API를_쓸_수_없다() throws Exception {
        JsonNode login = data(send("/api/auth/login", Map.of("loginId", "flowuser", "password", "goodpassword")));

        mockMvc.perform(get("/api/members/me")
                        .header("Authorization", "Bearer " + login.get("refreshSession").asText()))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions reissue(String refreshSession) throws Exception {
        return send("/api/auth/reissue", Map.of("refreshSession", refreshSession));
    }

    private ResultActions send(String path, Map<String, String> body) throws Exception {
        return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private JsonNode data(ResultActions result) throws Exception {
        return json.readTree(result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("data");
    }
}
