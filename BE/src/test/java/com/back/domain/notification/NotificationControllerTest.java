package com.back.domain.notification;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.notification.service.NotificationService;
import com.back.support.TestLogin;
import com.jayway.jsonpath.JsonPath;
import org.assertj.core.api.Assertions;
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
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class NotificationControllerTest {

    private static final String BASE = "/api/v1/notifications";

    @Autowired MockMvc mockMvc;
    @Autowired MemberRepository members;
    @Autowired TestLogin testLogin;
    @Autowired JdbcTemplate jdbc;
    @Autowired NotificationService service;

    private Long me;
    private String mine;
    private String others;

    @BeforeEach
    void setUp() {
        me = members.save(Member.createLocal("noti1", "pw", "noti1@x.com", "알림받는이")).getId();
        Long other = members.save(Member.createLocal("noti2", "pw", "noti2@x.com", "다른회원")).getId();
        mine = "Bearer " + testLogin.accessToken(me);
        others = "Bearer " + testLogin.accessToken(other);
    }

    private Long add(int source, String age) {
        return jdbc.queryForObject("insert into notification (recipient_id, type, source_id, subject, created_at) "
                + "values (?, 'RECRUITMENT_APPLIED', ?, ?, now() - ?::interval) returning id", Long.class, me, source,
                "공고" + source, age);
    }

    private MockHttpServletRequestBuilder as(String bearer, MockHttpServletRequestBuilder request) {
        return request.header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON);
    }

    private void expectUnread(int count) throws Exception {
        mockMvc.perform(as(mine, get(BASE + "/unread-count"))).andExpect(jsonPath("$.data.count").value(count));
    }

    @Test
    void 로그인해야_보고_내_것만_최근_순으로_이어_본다() throws Exception {
        add(1, "3 hours");
        add(2, "2 hours");
        add(3, "1 hour");

        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        mockMvc.perform(as(others, get(BASE))).andExpect(jsonPath("$.data.items").isEmpty());
        String first = mockMvc.perform(as(mine, get(BASE).param("size", "2")))
                .andExpect(jsonPath("$.data.items[*].subject", contains("공고3", "공고2")))
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(as(mine, get(BASE).param("size", "2").param("cursor", (String) JsonPath.read(first, "$.data.nextCursor"))))
                .andExpect(jsonPath("$.data.items[*].subject", contains("공고1")))
                .andExpect(jsonPath("$.data.nextCursor").isEmpty());
    }

    @Test
    void 남이_읽음으로_바꿀_수_없고_처음_읽은_시각을_지킨다() throws Exception {
        Long id = add(1, "1 hour");
        mockMvc.perform(as(others, post(BASE + "/" + id + "/read"))).andExpect(status().isOk());
        expectUnread(1);

        mockMvc.perform(as(mine, post(BASE + "/" + id + "/read"))).andExpect(status().isOk());
        expectUnread(0);
        jdbc.update("update notification set read_at = '2026-01-01' where id = ?", id);
        mockMvc.perform(as(mine, post(BASE + "/" + id + "/read"))).andExpect(status().isOk());
        Assertions.assertThat(jdbc.queryForObject("select count(*) from notification where read_at = '2026-01-01'",
                Integer.class)).isEqualTo(1);
    }

    @Test
    void 모두_읽음은_화면에서_본_것까지만이다() throws Exception {
        add(1, "2 hours");
        Long seen = add(2, "1 hour");
        add(3, "0 hours");

        mockMvc.perform(as(others, post(BASE + "/read-all")).content("{\"upToId\":" + seen + "}")).andExpect(status().isOk());
        expectUnread(3);
        mockMvc.perform(as(mine, post(BASE + "/read-all")).content("{\"upToId\":" + seen + "}")).andExpect(status().isOk());
        expectUnread(1);
        mockMvc.perform(as(mine, post(BASE + "/read-all")).content("{}")).andExpect(status().isBadRequest());
    }

    @Test
    void 메일은_묶음마다_끄고_켠다() throws Exception {
        String path = BASE + "/email-settings/VERIFICATION";
        for (int i = 0; i < 2; i++) { // 두 번 꺼도 같다
            mockMvc.perform(as(mine, put(path)).content("{\"enabled\":false}")).andExpect(status().isOk());
        }
        mockMvc.perform(as(mine, get(BASE + "/email-settings")))
                .andExpect(jsonPath("$.data.length()").value(5))
                .andExpect(jsonPath("$.data[?(@.topic == 'VERIFICATION')].enabled", contains(false)))
                .andExpect(jsonPath("$.data[?(@.topic == 'NICKNAME')].enabled", contains(true)));
        mockMvc.perform(as(mine, put(path)).content("{\"enabled\":true}")).andExpect(status().isOk());
        mockMvc.perform(as(mine, get(BASE + "/email-settings")))
                .andExpect(jsonPath("$.data[?(@.enabled == false)]").isEmpty());
        mockMvc.perform(as(mine, put(BASE + "/email-settings/ALL")).content("{\"enabled\":true}")).andExpect(status().isBadRequest());
        mockMvc.perform(as(mine, put(path)).content("{}")).andExpect(status().isBadRequest());
    }

    @Test
    void 구십_일이_지난_알림을_지운다() throws Exception {
        add(1, "91 days");
        add(2, "89 days");
        service.deleteOld();
        mockMvc.perform(as(mine, get(BASE))).andExpect(jsonPath("$.data.items[*].subject", contains("공고2")));
    }
}
