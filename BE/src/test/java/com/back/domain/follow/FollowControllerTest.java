package com.back.domain.follow;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.support.TestLogin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class FollowControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired MemberRepository members;
    @Autowired TestLogin testLogin;

    private Long me;
    private Long other;
    private String bearer;

    @BeforeEach
    void setUp() {
        me = members.save(Member.createLocal("a", "pw", "a@x.com", "나")).getId();
        other = members.save(Member.createLocal("b", "pw", "b@x.com", "첼리스트")).getId();
        bearer = "Bearer " + testLogin.accessToken(me);
    }

    @Test
    void 토큰이_없으면_401() throws Exception {
        for (String path : new String[] {"/" + other + "/follow", "/me/following", "/me/followers", "/me/follow-counts"}) {
            mockMvc.perform(get("/api/v1/members" + path)).andExpect(status().isUnauthorized());
        }
        mockMvc.perform(put("/api/v1/members/" + other + "/follow")).andExpect(status().isUnauthorized());
    }

    @Test
    void 팔로우하고_목록과_수를_보고_취소한다() throws Exception {
        String follow = "/api/v1/members/" + other + "/follow";
        mockMvc.perform(put(follow).header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.following").value(true));
        mockMvc.perform(get(follow).header("Authorization", bearer))
                .andExpect(jsonPath("$.data.following").value(true));
        mockMvc.perform(get("/api/v1/members/me/following").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(other))
                .andExpect(jsonPath("$.data.items[0].nickname").value("첼리스트"));
        mockMvc.perform(get("/api/v1/members/me/followers").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items").isEmpty());
        mockMvc.perform(get("/api/v1/members/me/follow-counts").header("Authorization", bearer))
                .andExpect(jsonPath("$.data.following").value(1)).andExpect(jsonPath("$.data.followers").value(0));
        mockMvc.perform(delete(follow).header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.following").value(false));
    }

    @Test
    void 나를_팔로우하면_409() throws Exception {
        mockMvc.perform(put("/api/v1/members/" + me + "/follow").header("Authorization", bearer))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.resultCode").value("409-33"));
    }

    @Test
    void 피드의_범위를_고르고_모르는_범위는_400() throws Exception {
        mockMvc.perform(get("/api/v1/feed/posts?scope=FOLLOWING").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items").isEmpty());
        mockMvc.perform(get("/api/v1/feed/posts?scope=MINE").header("Authorization", bearer))
                .andExpect(status().isBadRequest());
    }
}
