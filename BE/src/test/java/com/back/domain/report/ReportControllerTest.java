package com.back.domain.report;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.entity.Member;
import com.back.global.security.Role;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.performance.dto.request.PerformanceRequest;
import com.back.domain.performance.service.PerformanceService;
import com.back.support.TestLogin;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
class ReportControllerTest {

    private static final String ADMIN = "/api/v1/admin/reports";

    @Autowired MockMvc mockMvc;
    @Autowired MemberRepository members;
    @Autowired PerformanceService performances;
    @Autowired TestLogin testLogin;

    private Long id;
    private String organizer;
    private String reporter;
    private String admin;

    @BeforeEach
    void setUp() {
        Long owner = members.save(Member.createLocal("rep1", "pw", "rep1@x.com", "주최자")).getId();
        id = performances.register(owner, new PerformanceRequest("음악회", null, LocalDateTime.now().plusDays(3), "홀",
                null, null, null)).id();
        organizer = bearer(owner);
        reporter = bearer(members.save(Member.createLocal("rep2", "pw", "rep2@x.com", "신고자")).getId());
        Member boss = Member.createLocal("rep3", "pw", "rep3@x.com", "관리자");
        boss.promoteToAdmin();
        admin = bearer(members.save(boss).getId());
    }

    private String bearer(Long memberId) {
        return "Bearer " + testLogin.accessToken(memberId);
    }

    private static MockHttpServletRequestBuilder as(String bearer, MockHttpServletRequestBuilder request) {
        return request.header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON);
    }

    private MockHttpServletRequestBuilder report(String reason, String description) {
        return as(reporter, post("/api/v1/reports")).content(
                "{\"targetType\":\"PERFORMANCE\",\"targetId\":%d,\"reason\":\"%s\",\"description\":\"%s\"}"
                        .formatted(id, reason, description));
    }

    @Test
    void 신고하고_관리자가_숨기면_주최자는_사유만_본다() throws Exception {
        mockMvc.perform(report("FAKE", "")).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        mockMvc.perform(report("FAKE", "")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.resultCode").value("409-29"));

        mockMvc.perform(as(admin, get(ADMIN + "/open/count"))).andExpect(jsonPath("$.data.count").value(1));
        mockMvc.perform(as(admin, get(ADMIN + "/open"))).andExpect(jsonPath("$.data.items[0].title").value("음악회"));
        String target = ADMIN + "/targets/PERFORMANCE/" + id;
        String body = mockMvc.perform(as(admin, get(target)))
                .andExpect(jsonPath("$.data.reports[0].reporter.nickname").value("신고자"))
                .andReturn().getResponse().getContentAsString();
        int reportId = com.jayway.jsonpath.JsonPath.read(body, "$.data.reports[0].id");
        mockMvc.perform(as(admin, post(target + "/decisions")).content(
                        "{\"action\":\"HIDE\",\"reason\":\"확인되지 않는 공연\",\"contentVersion\":0,\"upToReportId\":" + reportId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("HIDDEN"))
                .andExpect(jsonPath("$.data.openCount").value(0));
        mockMvc.perform(as(admin, get(ADMIN + "/hidden"))).andExpect(jsonPath("$.data.items[0].state").value("HIDDEN"));

        String path = "/api/v1/performances/" + id;
        mockMvc.perform(as(organizer, get(path))).andExpect(jsonPath("$.data.hiding.reason").value("확인되지 않는 공연"));
        mockMvc.perform(as(admin, get(path))).andExpect(status().isOk());
        mockMvc.perform(as(reporter, get(path))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/public/performances/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void 기타는_설명이_있어야_한다() throws Exception {
        mockMvc.perform(report("OTHER", " ")).andExpect(status().isBadRequest());
        mockMvc.perform(report("FAKE", "가".repeat(501))).andExpect(status().isBadRequest());
        mockMvc.perform(report("NOPE", "")).andExpect(status().isBadRequest());
        mockMvc.perform(report("OTHER", "포스터를 도용했습니다.")).andExpect(status().isOk());
    }

    @Test
    void 로그인하지_않으면_신고할_수_없다() throws Exception {
        mockMvc.perform(post("/api/v1/reports").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/open", "/open/count", "/hidden", "/targets/PERFORMANCE/1"})
    void 관리자만_신고를_본다(String path) throws Exception {
        mockMvc.perform(as(reporter, get(ADMIN + path))).andExpect(status().isForbidden());
    }

    @Test
    void 관리자의_사유는_반드시_적고_없는_대상은_404다() throws Exception {
        String body = "{\"action\":\"HIDE\",\"reason\":\"%s\",\"contentVersion\":0}";
        mockMvc.perform(as(admin, post(ADMIN + "/targets/PERFORMANCE/" + id + "/decisions")).content(body.formatted(" ")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(as(admin, post(ADMIN + "/targets/PERFORMANCE/0/decisions")).content(body.formatted("사유")))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(admin, get(ADMIN + "/targets/NOPE/1"))).andExpect(status().isBadRequest());
    }
}
