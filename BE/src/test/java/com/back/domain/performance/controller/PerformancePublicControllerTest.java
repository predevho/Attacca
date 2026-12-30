package com.back.domain.performance.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.performance.entity.Performance;
import com.back.domain.performance.repository.PerformanceRepository;
import com.back.domain.verifiedperformer.dto.request.GrantRequest;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** 공연 공개 조회. "인증 없이 200"과 "회원 id 미노출"이 핵심 회귀다. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class PerformancePublicControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired MemberRepository memberRepository;
    @Autowired PerformanceRepository performanceRepository;
    @Autowired VerifiedPerformerService verifiedPerformerService;

    private Long organizerId;

    @BeforeEach
    void setUp() {
        Member organizer = memberRepository.save(
                Member.createLocal("pubperf", "pw", "pubperf@x.com", "공개주최자"));
        organizerId = organizer.getId();
        verifiedPerformerService.grant(new GrantRequest(organizerId, "지정", "공식 이메일로 확인"), 99L);
    }

    private Performance save(String title, LocalDateTime when) {
        return performanceRepository.save(Performance.create(organizerId, title, "소개", when,
                "한강아트홀", "베토벤", "3만원", null));
    }

    @Test
    void 인증_없이_목록을_볼_수_있다() throws Exception {
        save("다가오는 연주회", LocalDateTime.now().plusDays(3));

        mockMvc.perform(get("/api/v1/public/performances"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items[0].title").value("다가오는 연주회"));
    }

    @Test
    void 공개_응답은_주최자_닉네임과_뱃지를_주되_회원id는_주지_않는다() throws Exception {
        Long id = save("연주회", LocalDateTime.now().plusDays(3)).getId();

        String json = mockMvc.perform(get("/api/v1/public/performances/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.organizer.nickname").value("공개주최자"))
                .andExpect(jsonPath("$.data.organizer.verified").value(true))
                .andExpect(jsonPath("$.data.organizer.id").doesNotExist())
                .andExpect(jsonPath("$.data.updatedAt").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        // 필드명이 바뀌어도 회원 id 값 자체가 새지 않는지 본다.
        assertThat(json).doesNotContain("\"" + organizerId + "\"");
        assertThat(json).doesNotContain(":" + organizerId + ",");
    }

    @Test
    void SCHEDULED는_범위_안의_공연만_이른순으로_준다() throws Exception {
        save("중순", LocalDateTime.of(2026, 9, 16, 19, 0));
        save("초순", LocalDateTime.of(2026, 9, 2, 19, 0));
        save("다음달", LocalDateTime.of(2026, 10, 2, 19, 0));

        mockMvc.perform(get("/api/v1/public/performances")
                        .param("scope", "SCHEDULED")
                        .param("from", "2026-09-01T00:00:00")
                        .param("to", "2026-10-01T00:00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].title").value("초순"))
                .andExpect(jsonPath("$.data.items[1].title").value("중순"))
                .andExpect(jsonPath("$.data.items.length()").value(2));
    }

    @Test
    void SCHEDULED인데_범위가_없으면_400_01() throws Exception {
        mockMvc.perform(get("/api/v1/public/performances").param("scope", "SCHEDULED"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.resultCode").value("400-01"));
    }

    @Test
    void 취소와_이전_일정은_비회원도_본다() throws Exception {
        LocalDateTime before = LocalDateTime.of(2027, 3, 2, 19, 30);
        Performance performance = save("연주회", before);
        performance.edit("연주회", null, before.plusDays(7), "롯데홀", null, null, null);
        performance.cancel("연주자 부상");
        performanceRepository.saveAndFlush(performance);

        mockMvc.perform(get("/api/v1/public/performances/" + performance.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cancellation.reason").value("연주자 부상"))
                .andExpect(jsonPath("$.data.cancellation.canceledAt").isNotEmpty())
                .andExpect(jsonPath("$.data.previousSchedules[0].performedAt").value("2027-03-02T19:30:00"))
                .andExpect(jsonPath("$.data.previousSchedules[0].venue").value("한강아트홀"))
                .andExpect(jsonPath("$.data.previousSchedules[0].changedAt").isNotEmpty());
    }

    @Test
    void 커서로_이어_읽고_잘못된_커서는_400_01() throws Exception {
        save("먼저", LocalDateTime.now().plusDays(1));
        save("나중", LocalDateTime.now().plusDays(2));

        String body = mockMvc.perform(get("/api/v1/public/performances").param("size", "1"))
                .andExpect(jsonPath("$.data.items[0].title").value("먼저"))
                .andReturn().getResponse().getContentAsString();
        String cursor = JsonPath.read(body, "$.data.nextCursor");
        mockMvc.perform(get("/api/v1/public/performances").param("size", "1").param("cursor", cursor))
                .andExpect(jsonPath("$.data.items[0].title").value("나중"))
                .andExpect(jsonPath("$.data.nextCursor").isEmpty());

        mockMvc.perform(get("/api/v1/public/performances").param("cursor", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.resultCode").value("400-01"));
    }

    @Test
    void 삭제되거나_없는_공연은_404_07() throws Exception {
        Performance removed = save("삭제됨", LocalDateTime.now().plusDays(1));
        removed.delete();
        performanceRepository.saveAndFlush(removed);

        mockMvc.perform(get("/api/v1/public/performances/" + removed.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.resultCode").value("404-07"));
    }

    @Test
    void scope를_소문자로_보내면_400_01() throws Exception {
        mockMvc.perform(get("/api/v1/public/performances").param("scope", "upcoming"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.resultCode").value("400-01"));
    }

    @Test
    void 공개_경로에는_쓰기가_없다() throws Exception {
        mockMvc.perform(post("/api/v1/public/performances")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error.resultCode").value("405-01"));
    }
}
