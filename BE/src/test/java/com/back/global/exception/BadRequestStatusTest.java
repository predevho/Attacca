package com.back.global.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * 잘못된 요청은 서버 오류(5xx)로 답하지 않는다.
 *
 * <p>배포 스크립트가 5xx 수를 보고 되돌리므로, 이상한 요청 몇 번에 정상 배포가 취소될 수 있다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class BadRequestStatusTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("DB가 저장할 수 없는 문자(NUL)가 본문에 있으면 400")
    void nulInBody() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loginId\": \"abc\\u0000def\", \"password\": \"goodpassword\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.resultCode").value("400-01"));
    }

    @Test
    @DisplayName("DB가 저장할 수 없는 문자(NUL)가 검색 조건에 있으면 400")
    void nulInQuery() throws Exception {
        mockMvc.perform(get("/api/v1/public/recruitments").param("region", "\u0000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.resultCode").value("400-01"));
    }

    @Test
    @DisplayName("지원하지 않는 본문 형식이면 415")
    void unsupportedContentType() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.TEXT_PLAIN).content("hello"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.error.resultCode").value("415-01"));
    }
}
