package com.back.domain.recruitment.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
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
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class RecruitmentApplicationControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired MemberRepository memberRepository;
    @Autowired TestLogin testLogin;

    private String authorBearer;
    private String applicantBearer;

    private static final String POSTING_BODY = "{\"title\":\"첼로 구함\",\"description\":\"설명\","
            + "\"parts\":[{\"instrument\":\"CELLO\",\"headcount\":1}],\"region\":\"11650\",\"payType\":\"PAID\",\"deadline\":\"%s\"}";
    private static final String APPLY_BODY = "{\"instrument\":\"CELLO\",\"message\":\"첼로 지원합니다\"}";

    private static String futureDateTime() {
        return LocalDate.now().plusDays(7).atTime(19, 30).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    @BeforeEach
    void setUp() {
        Member author = memberRepository.save(Member.createLocal("author", "pw", "a@x.com", "작성자"));
        authorBearer = "Bearer " + testLogin.accessToken(author.getId());
        Member applicant = memberRepository.save(
                Member.createLocal("app", "pw", "p@x.com", "지원자"));
        applicantBearer = "Bearer " + testLogin.accessToken(applicant.getId());
    }

    private String createPosting() throws Exception {
        String json = mockMvc.perform(post("/api/v1/recruitments").header("Authorization", authorBearer)
                        .contentType(MediaType.APPLICATION_JSON).content(POSTING_BODY.formatted(futureDateTime())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        // author.id(중첩) 등 다른 "id" 필드와 섞이지 않도록 첫 번째 "id"(최상위 공고 id)만 지연 매칭한다.
        return json.replaceAll(".*?\"id\":(\\d+).*", "$1");
    }

    private String apply(String postingId) throws Exception {
        String json = mockMvc.perform(post("/api/v1/recruitments/" + postingId + "/applications")
                        .header("Authorization", applicantBearer)
                        .contentType(MediaType.APPLICATION_JSON).content(APPLY_BODY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        // applicant.id(중첩) 등 다른 "id" 필드와 섞이지 않도록 첫 번째 "id"(최상위 지원 id)만 지연 매칭한다.
        return json.replaceAll(".*?\"id\":(\\d+).*", "$1");
    }

    @Test
    void 지원하면_PENDING으로_생성된다() throws Exception {
        String postingId = createPosting();
        mockMvc.perform(post("/api/v1/recruitments/" + postingId + "/applications")
                        .header("Authorization", applicantBearer)
                        .contentType(MediaType.APPLICATION_JSON).content(APPLY_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.applicant.nickname").value("지원자"));
    }

    @Test
    void 본인공고_지원은_409() throws Exception {
        String postingId = createPosting();
        mockMvc.perform(post("/api/v1/recruitments/" + postingId + "/applications")
                        .header("Authorization", authorBearer)
                        .contentType(MediaType.APPLICATION_JSON).content(APPLY_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.resultCode").value("409-09"));
    }

    @Test
    void 작성자는_지원자목록을_보고_수락한다() throws Exception {
        String postingId = createPosting();
        String applicationId = apply(postingId);

        mockMvc.perform(get("/api/v1/recruitments/" + postingId + "/applications")
                        .header("Authorization", authorBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].message").value("첼로 지원합니다"));

        mockMvc.perform(post("/api/v1/recruitments/applications/" + applicationId + "/accept")
                        .header("Authorization", authorBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"));
    }

    @Test
    void 작성자는_지원자를_거절한다() throws Exception {
        String postingId = createPosting();
        String applicationId = apply(postingId);

        mockMvc.perform(post("/api/v1/recruitments/applications/" + applicationId + "/reject")
                        .header("Authorization", authorBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));
    }

    @Test
    void 지원자는_내지원목록을_보고_철회한다() throws Exception {
        String postingId = createPosting();
        String applicationId = apply(postingId);

        mockMvc.perform(get("/api/v1/recruitments/applications/me")
                        .header("Authorization", applicantBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].status").value("PENDING"));

        mockMvc.perform(post("/api/v1/recruitments/applications/" + applicationId + "/withdraw")
                        .header("Authorization", applicantBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WITHDRAWN"));
    }

    @Test
    void 타인이_지원자목록조회는_403() throws Exception {
        String postingId = createPosting();
        apply(postingId);

        mockMvc.perform(get("/api/v1/recruitments/" + postingId + "/applications")
                        .header("Authorization", applicantBearer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.resultCode").value("403-01"));
    }

    @Test
    void 지원_응답에_공고_제목이_함께_온다() throws Exception {
        // 제목이 없으면 '내 지원 현황'에서 "공고 #1"로만 보인다 —
        // 지원이 여러 건이면 뭐가 뭔지 알 수 없다(2026-09-09 화면에서 확인).
        String postingId = createPosting();
        apply(postingId);

        mockMvc.perform(get("/api/v1/recruitments/applications/me")
                        .header("Authorization", applicantBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].postingTitle").value("첼로 구함"));
    }

    @Test
    void 작성자가_보는_지원자_목록에도_공고_제목이_온다() throws Exception {
        String postingId = createPosting();
        apply(postingId);

        mockMvc.perform(get("/api/v1/recruitments/" + postingId + "/applications")
                        .header("Authorization", authorBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].postingTitle").value("첼로 구함"));
    }

    @Test
    void 이_공고에_낸_내_지원을_조회한다() throws Exception {
        String postingId = createPosting();
        String applicationId = apply(postingId);

        mockMvc.perform(get("/api/v1/recruitments/" + postingId + "/applications/me")
                        .header("Authorization", applicantBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(Long.parseLong(applicationId)))
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void 지원한_적이_없으면_남의_지원이_있어도_null이다() throws Exception {
        String postingId = createPosting();
        apply(postingId);
        Member other = memberRepository.save(Member.createLocal("other", "pw", "o@x.com", "다른회원"));

        mockMvc.perform(get("/api/v1/recruitments/" + postingId + "/applications/me")
                        .header("Authorization", "Bearer "
                                + testLogin.accessToken(other.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void 거절된_뒤_다시_지원하면_새_지원이_조회된다() throws Exception {
        String postingId = createPosting();
        String first = apply(postingId);
        mockMvc.perform(post("/api/v1/recruitments/applications/" + first + "/reject")
                .header("Authorization", authorBearer)).andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/recruitments/" + postingId + "/applications/me")
                        .header("Authorization", applicantBearer))
                .andExpect(jsonPath("$.data.status").value("REJECTED"));

        String second = apply(postingId);
        mockMvc.perform(get("/api/v1/recruitments/" + postingId + "/applications/me")
                        .header("Authorization", applicantBearer))
                .andExpect(jsonPath("$.data.id").value(Long.parseLong(second)))
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void 없는_공고의_내_지원은_404이고_비로그인은_401이다() throws Exception {
        mockMvc.perform(get("/api/v1/recruitments/999999/applications/me")
                        .header("Authorization", applicantBearer))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/recruitments/" + createPosting() + "/applications/me"))
                .andExpect(status().isUnauthorized());
    }
}
