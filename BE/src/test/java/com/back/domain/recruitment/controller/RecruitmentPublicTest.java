package com.back.domain.recruitment.controller;

import static com.back.support.TestRecruitment.SEOCHO;
import static com.back.support.TestRecruitment.partRequests;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.entity.Instrument;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.recruitment.dto.request.ApplyRecruitmentRequest;
import com.back.domain.recruitment.dto.request.RecruitmentPostingRequest;
import com.back.domain.recruitment.entity.PayType;
import com.back.domain.recruitment.service.RecruitmentApplicationService;
import com.back.domain.recruitment.service.RecruitmentPostingService;
import com.back.support.TestLogin;
import com.back.support.TestWithdrawals;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 비회원에게 보이는 공고와, 작성자가 탈퇴할 때 공고가 보이는 범위. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RecruitmentPublicTest {

    private static final String PUBLIC = "/api/v1/public/recruitments";
    private static final String MEMBERS = "/api/v1/recruitments";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired MemberRepository members;
    @Autowired RecruitmentPostingService postings;
    @Autowired RecruitmentApplicationService applications;
    @Autowired TestLogin login;
    @Autowired TestWithdrawals withdrawals;

    private Long author;
    private Long applicant;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from recruitment_application");
        jdbc.update("delete from recruitment_part");
        jdbc.update("delete from recruitment_posting");
        author = saveMember();
        applicant = saveMember();
    }

    @Test
    void 비회원도_목록과_상세를_보지만_작성자는_닉네임과_배지만_안다() throws Exception {
        Long id = write("첼로 구함", Instrument.CELLO);
        String nickname = members.findById(author).orElseThrow().getNickname();

        for (JsonNode posting : List.of(read(get(PUBLIC)).at("/items/0"), read(get(PUBLIC + "/" + id)))) {
            assertThat(posting.get("id").asLong()).isEqualTo(id);
            assertThat(posting.get("title").asText()).isEqualTo("첼로 구함");
            assertThat(posting.at("/parts/0/instrument").asText()).isEqualTo("CELLO");
            assertThat(posting.get("author")).isEqualTo(json.readTree(
                    "{\"nickname\":\"" + nickname + "\",\"verified\":false}"));
        }
    }

    @Test
    void 쓰기와_지원과_회원용_주소는_여전히_로그인해야_한다() throws Exception {
        Long id = write("첼로 구함", Instrument.CELLO);

        mockMvc.perform(get(MEMBERS + "/" + id)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(MEMBERS + "/" + id + "/applications").contentType(MediaType.APPLICATION_JSON)
                .content("{\"instrument\":\"CELLO\",\"message\":\"m\"}")).andExpect(status().isUnauthorized());
        mockMvc.perform(post(PUBLIC).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(get("/api/v1/admin/anything")).andExpect(status().isUnauthorized());
    }

    @Test
    void 비회원도_조건을_걸어_이어_읽는다() throws Exception {
        Long first = write("첼로 1", Instrument.CELLO);
        write("비올라", Instrument.VIOLA);
        Long second = write("첼로 2", Instrument.CELLO);
        Long third = write("첼로 3", Instrument.CELLO);

        JsonNode page = read(get(PUBLIC).param("instrument", "CELLO").param("size", "2"));
        assertThat(ids(page)).containsExactly(third, second);
        JsonNode last = read(get(PUBLIC).param("instrument", "CELLO").param("size", "2")
                .param("cursor", page.get("nextCursor").asText()));
        assertThat(ids(last)).containsExactly(first);
        assertThat(last.get("nextCursor").isNull()).isTrue();
    }

    @Test
    void 같은_시각에_올라온_공고도_빠지거나_겹치지_않는다() throws Exception {
        List<Long> written = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            written.add(0, write("공고 " + i, Instrument.CELLO));
        }
        jdbc.update("update recruitment_posting set created_at = '2026-12-01 09:00:00.123456'");

        List<Long> seen = new ArrayList<>();
        MockHttpServletRequestBuilder request = get(PUBLIC).param("size", "2");
        JsonNode page = read(request);
        seen.addAll(ids(page));
        // 읽는 도중에 새 공고가 올라와도 이미 본 것이 다시 나오지 않는다.
        write("새 공고", Instrument.CELLO);
        while (!page.get("nextCursor").isNull()) {
            page = read(get(PUBLIC).param("size", "2").param("cursor", page.get("nextCursor").asText()));
            seen.addAll(ids(page));
        }

        assertThat(seen).containsExactlyElementsOf(written);
    }

    @Test
    void 읽을_수_없는_커서는_400이다() throws Exception {
        for (String cursor : List.of("1", "가나다", "MSwy")) {
            mockMvc.perform(get(PUBLIC).param("cursor", cursor)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("INVALID_INPUT_VALUE"));
        }
    }

    @Test
    void 작성자가_탈퇴를_신청하면_공고를_감추고_취소하면_그대로_되돌린다() throws Exception {
        Long id = write("첼로 구함", Instrument.CELLO);
        applications.apply(applicant, id, new ApplyRecruitmentRequest(Instrument.CELLO, "지원합니다"));
        String viewer = "Bearer " + login.accessToken(saveMember());

        requestWithdrawal(author);

        mockMvc.perform(get(PUBLIC + "/" + id)).andExpect(status().isNotFound());
        mockMvc.perform(get(MEMBERS + "/" + id).header("Authorization", viewer)).andExpect(status().isNotFound());
        assertThat(ids(read(get(PUBLIC)))).isEmpty();
        assertThat(ids(read(get(PUBLIC).param("scope", "ALL")))).isEmpty();
        mockMvc.perform(post(MEMBERS + "/" + id + "/applications").header("Authorization", viewer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"instrument\":\"CELLO\",\"message\":\"m\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("RECRUITMENT_NOT_FOUND"));
        assertMyPosting("첼로 구함", "HIDDEN");

        jdbc.update("update member set withdrawal_requested_at = null, withdrawal_id = null where id = ?", author);

        JsonNode restored = read(get(PUBLIC + "/" + id));
        assertThat(restored.get("closed").asBoolean()).as("감췄다고 마감되지는 않는다").isFalse();
        assertMyPosting("첼로 구함", "VISIBLE");
    }

    @Test
    void 감춘_공고의_지원도_지원자가_거둘_수_있다() {
        Long id = write("첼로 구함", Instrument.CELLO);
        Long application = applications.apply(applicant, id,
                new ApplyRecruitmentRequest(Instrument.CELLO, "지원합니다")).id();
        requestWithdrawal(author);

        assertThat(applications.withdraw(applicant, application).status().name()).isEqualTo("WITHDRAWN");
    }

    @Test
    void 탈퇴가_확정되면_공고는_마감되어_남고_작성자를_알_수_없다() throws Exception {
        Long id = write("첼로 구함", Instrument.CELLO);
        Long others = postings.register(applicant, request("남의 공고", Instrument.CELLO)).id();
        applications.apply(applicant, id, new ApplyRecruitmentRequest(Instrument.CELLO, "지원합니다"));

        withdrawals.withdraw(author);

        JsonNode posting = read(get(PUBLIC + "/" + id));
        assertThat(posting.get("closed").asBoolean()).isTrue();
        assertThat(posting.at("/author/nickname").asText()).isEqualTo("탈퇴한회원");
        assertThat(ids(read(get(PUBLIC)))).as("남의 공고는 그대로 모집한다").containsExactly(others);
        assertMyPosting("첼로 구함", "ABANDONED");
    }

    @Test
    void 지운_공고는_비회원에게도_보이지_않는다() throws Exception {
        Long id = write("첼로 구함", Instrument.CELLO);
        applications.apply(applicant, id, new ApplyRecruitmentRequest(Instrument.CELLO, "지원합니다"));
        postings.deletePosting(author, false, id);

        mockMvc.perform(get(PUBLIC + "/" + id)).andExpect(status().isNotFound());
        assertThat(ids(read(get(PUBLIC).param("scope", "ALL")))).isEmpty();
        assertMyPosting(null, "DELETED");
    }

    @Test
    void 내_지원과_지원자_목록도_커서로_이어_읽는다() throws Exception {
        Long id = write("첼로 구함", Instrument.CELLO);
        List<Long> sent = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Long application = applications.apply(applicant, id,
                    new ApplyRecruitmentRequest(Instrument.CELLO, "지원합니다")).id();
            applications.withdraw(applicant, application);
            sent.add(0, application);
        }
        jdbc.update("update recruitment_application set created_at = '2026-12-01 09:00:00.5'");

        assertThat(readAll(MEMBERS + "/applications/me", applicant)).containsExactlyElementsOf(sent);
        assertThat(readAll(MEMBERS + "/" + id + "/applications", author)).containsExactlyElementsOf(sent);
    }

    private List<Long> readAll(String path, Long memberId) throws Exception {
        String bearer = "Bearer " + login.accessToken(memberId);
        List<Long> seen = new ArrayList<>();
        JsonNode page = read(get(path).param("size", "2").header("Authorization", bearer));
        assertThat(ids(page)).hasSize(2);
        seen.addAll(ids(page));
        page = read(get(path).param("size", "2").param("cursor", page.get("nextCursor").asText())
                .header("Authorization", bearer));
        seen.addAll(ids(page));
        assertThat(page.get("nextCursor").isNull()).isTrue();
        return seen;
    }

    private void assertMyPosting(String title, String state) {
        assertThat(applications.getMyApplications(applicant, null, 10).items()).singleElement().satisfies(mine -> {
            assertThat(mine.postingTitle()).isEqualTo(title);
            assertThat(mine.postingState().name()).isEqualTo(state);
        });
    }

    private JsonNode read(MockHttpServletRequestBuilder request) throws Exception {
        return json.readTree(mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).get("data");
    }

    private static List<Long> ids(JsonNode page) {
        List<Long> ids = new ArrayList<>();
        page.get("items").forEach(item -> ids.add(item.get("id").asLong()));
        return ids;
    }

    private Long write(String title, Instrument instrument) {
        return postings.register(author, request(title, instrument)).id();
    }

    private static RecruitmentPostingRequest request(String title, Instrument instrument) {
        return new RecruitmentPostingRequest(title, "설명", partRequests(1, instrument), SEOCHO, null, PayType.PAID,
                null, null);
    }

    private void requestWithdrawal(Long memberId) {
        jdbc.update("update member set withdrawal_requested_at = now(), withdrawal_id = 'w' where id = ?", memberId);
    }

    private Long saveMember() {
        String name = "u" + UUID.randomUUID().toString().substring(0, 12);
        return members.save(Member.createLocal(name, "pw", name + "@attacca.com", name)).getId();
    }
}
