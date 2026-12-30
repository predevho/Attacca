package com.back.domain.performance.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.global.storage.metadata.FileMetadataRepository;
import java.util.UUID;
import com.back.support.TestFiles;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.verifiedperformer.dto.request.GrantRequest;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import com.back.support.TestLogin;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class PerformanceControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired MemberRepository memberRepository;
    @Autowired FileMetadataRepository files;
    @Autowired TestLogin testLogin;
    @Autowired VerifiedPerformerService verifiedPerformerService;

    private Long verifiedId;
    private String verifiedBearer;
    private String normalBearer;
    private String adminBearer;

    private static final String BODY = "{\"title\":\"리사이틀\",\"description\":\"소개\","
            + "\"performedAt\":\"%s\",\"venue\":\"예술의전당\","
            + "\"program\":\"베토벤\",\"ticketInfo\":\"3만원\",\"ticketUrl\":\"https://t.example/1\"}";

    private static String futureDateTime() {
        return LocalDate.now().plusDays(7).atTime(19, 30).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    @BeforeEach
    void setUp() {
        Member verified = memberRepository.save(Member.createLocal("perf", "pw", "perf@x.com", "연주자"));
        verifiedPerformerService.grant(new GrantRequest(verified.getId(), "지정", "공식 이메일로 확인"), 99L);
        verifiedId = verified.getId();
        verifiedBearer = "Bearer " + testLogin.accessToken(verified.getId());

        Member normal = memberRepository.save(Member.createLocal("norm", "pw", "norm@x.com", "일반"));
        normalBearer = "Bearer " + testLogin.accessToken(normal.getId());

        adminBearer = "Bearer " + testLogin.adminToken();
    }

    private String register(String bearer) throws Exception {
        String json = mockMvc.perform(post("/api/v1/performances").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.formatted(futureDateTime())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        // organizer.id(중첩) 등 다른 "id" 필드와 섞이지 않도록 첫 번째 "id"(최상위 공연 id)만 지연 매칭한다.
        return json.replaceAll(".*?\"id\":(\\d+).*", "$1");
    }

    @Test
    void 토큰_없이_등록은_401() throws Exception {
        mockMvc.perform(post("/api/v1/performances")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.formatted(futureDateTime())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 인증연주자는_등록하고_목록에_보인다() throws Exception {
        register(verifiedBearer);
        mockMvc.perform(get("/api/v1/public/performances").param("scope", "UPCOMING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].title").value("리사이틀"))
                .andExpect(jsonPath("$.data.items[0].organizer.nickname").value("연주자"))
                .andExpect(jsonPath("$.data.nextCursor").isEmpty());
    }

    @Test
    void 주최자는_사유를_적어_취소한다() throws Exception {
        String id = register(verifiedBearer);
        mockMvc.perform(cancel(id, verifiedBearer, " ")).andExpect(status().isBadRequest());
        mockMvc.perform(cancel(id, verifiedBearer, "가".repeat(501))).andExpect(status().isBadRequest());
        mockMvc.perform(cancel(id, normalBearer, "사유")).andExpect(status().isForbidden());
        // 관리자는 지울 수만 있다. 주최자 대신 사유를 적지 않는다.
        mockMvc.perform(cancel(id, adminBearer, "사유")).andExpect(status().isForbidden());

        mockMvc.perform(cancel(id, verifiedBearer, "연주자 부상"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cancellation.reason").value("연주자 부상"));
        mockMvc.perform(cancel(id, verifiedBearer, "연주자 부상"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.resultCode").value("409-27"));
    }

    private static MockHttpServletRequestBuilder cancel(String id, String bearer, String reason) {
        return post("/api/v1/performances/" + id + "/cancel").header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"%s\"}".formatted(reason));
    }

    @Test
    void 인증하지_않은_회원도_등록한다() throws Exception {
        mockMvc.perform(post("/api/v1/performances").header("Authorization", normalBearer)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.formatted(futureDateTime())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.organizer.verified").value(false));
    }

    @Test
    void 어드민은_등록할_수_있다() throws Exception {
        mockMvc.perform(post("/api/v1/performances").header("Authorization", adminBearer)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.formatted(futureDateTime())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("리사이틀"));
    }

    @Test
    void 공연명_누락은_400() throws Exception {
        mockMvc.perform(post("/api/v1/performances").header("Authorization", verifiedBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\",\"performedAt\":\"%s\",\"venue\":\"홀\"}".formatted(futureDateTime())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.resultCode").value("400-01"));
    }

    @Test
    void 타인_수정은_403() throws Exception {
        String id = register(verifiedBearer);
        mockMvc.perform(put("/api/v1/performances/" + id).header("Authorization", normalBearer)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.formatted(futureDateTime())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.resultCode").value("403-01"));
    }

    @Test
    void 어드민은_타인_공연을_삭제할_수_있다() throws Exception {
        String id = register(verifiedBearer);
        mockMvc.perform(delete("/api/v1/performances/" + id).header("Authorization", adminBearer))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/performances/" + id).header("Authorization", verifiedBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.resultCode").value("404-07"));
    }

    @Test
    void 주최자는_포스터를_올린다() throws Exception {
        String id = register(verifiedBearer);
        Long file = uploaded("poster.png", "image/png");

        mockMvc.perform(put("/api/v1/performances/" + id + "/poster")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"uploadId\":" + file + "}")
                        .header("Authorization", verifiedBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.posterImageUrl").isNotEmpty());
    }

    /**
     * 티켓 링크는 화면에서 `<a href>`로 그려지고, 공연 상세는 **비로그인 공개 화면**이다.
     * `javascript:`가 저장되면 링크를 누른 방문자의 브라우저에서 스크립트가 돈다(저장형 XSS).
     */
    @Test
    void 티켓_링크는_http_스킴만_받는다() throws Exception {
        for (String bad : new String[] {"javascript:alert(1)", "data:text/html,<script>x</script>", "  javascript:alert(1)"}) {
            mockMvc.perform(post("/api/v1/performances")
                            .header("Authorization", verifiedBearer)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"title":"t","performedAt":"%s","venue":"홀","ticketUrl":"%s"}
                                    """.formatted(futureDateTime(), bad)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void 티켓_링크가_https면_통과한다() throws Exception {
        mockMvc.perform(post("/api/v1/performances")
                        .header("Authorization", verifiedBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"t","performedAt":"%s","venue":"홀","ticketUrl":"https://example.com/t"}
                                """.formatted(futureDateTime())))
                .andExpect(status().isOk());
    }

    private Long uploaded(String name, String contentType) {
        return files.save(TestFiles.temporary("files/" + UUID.randomUUID(), name, contentType, 10L, verifiedId)).getId();
    }
}
