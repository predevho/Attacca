package com.back.global.security.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.global.security.jwt.JwtProvider;
import com.back.global.security.session.SessionStore;
import com.back.global.security.token.TokenIssuer;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.annotation.Transactional;

/** 내 기기 목록과 기기별 로그아웃. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class LoginSessionControllerTest {

    private static final String PATH = "/api/members/me/sessions";
    private static final String PC = "Mozilla/5.0 (Windows NT 10.0) Chrome/143.0.0.0 Safari/537.36";
    private static final String PHONE = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) Safari/604.1";

    @Autowired MockMvc mockMvc;
    @Autowired MemberRepository members;
    @Autowired TokenIssuer tokenIssuer;
    @Autowired JwtProvider jwt;
    @Autowired SessionStore store;
    @Autowired StringRedisTemplate redis;

    private Long me;
    private String pc;
    private String phone;

    @BeforeEach
    void setUp() {
        me = members.save(Member.createLocal("devices1", "pw", "devices@attacca.com", "기기")).getId();
        pc = tokenIssuer.issue(me, PC).accessToken();
        phone = tokenIssuer.issue(me, PHONE).accessToken();
    }

    @Test
    void 지금_기기를_맨_앞에_두고_나머지는_최근에_쓴_순서로_준다() throws Exception {
        String old = tokenIssuer.issue(me, null).accessToken();
        Instant now = Instant.now();
        lastUsed(pc, now.minusSeconds(300));
        lastUsed(phone, now.minusSeconds(100));
        lastUsed(old, now.minusSeconds(200));

        list(pc).andExpect(jsonPath("$.data[*].id", contains(sid(pc), sid(phone), sid(old))))
                .andExpect(jsonPath("$.data[*].current", contains(true, false, false)))
                .andExpect(jsonPath("$.data[*].device",
                        contains("Windows · Chrome", "iPhone · Safari", "알 수 없는 기기")))
                .andExpect(jsonPath("$.data[0].clientType").value("WEB"))
                .andExpect(jsonPath("$.data[0].lastUsedAt").value(Matchers.startsWith(LocalDateTime
                        .ofInstant(now.minusSeconds(300), ZoneId.systemDefault()).toString().substring(0, 16))))
                .andExpect(content().string(Matchers.not(Matchers.containsStringIgnoringCase("hash"))));
    }

    @Test
    void 기간이_지나_사라진_로그인은_보이지_않고_목록에서도_지운다() throws Exception {
        redis.delete("auth:session:" + sid(phone));

        list(pc).andExpect(jsonPath("$.data", hasSize(1)));

        assertThat(redis.opsForSet().members("auth:session:member:" + me)).containsExactly(sid(pc));
    }

    @Test
    void 한_기기만_로그아웃한다() throws Exception {
        call(HttpMethod.DELETE, PATH + "/" + sid(phone), pc).andExpect(status().isOk());

        call(HttpMethod.GET, PATH, phone).andExpect(status().isUnauthorized());
        list(pc).andExpect(jsonPath("$.data[*].id", contains(sid(pc))));
        call(HttpMethod.DELETE, PATH + "/" + sid(phone), pc).andExpect(status().isOk()); // 다시 눌러도 된다
    }

    @Test
    void 남의_기기는_로그아웃할_수_없고_있는지도_알_수_없다() throws Exception {
        Long other = members.save(Member.createLocal("devices2", "pw", "other@attacca.com", "남")).getId();
        String theirs = tokenIssuer.issue(other, PC).accessToken();

        String existing = call(HttpMethod.DELETE, PATH + "/" + sid(theirs), pc).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String missing = call(HttpMethod.DELETE, PATH + "/none", pc).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(existing).isEqualTo(missing);
        list(theirs).andExpect(jsonPath("$.data", hasSize(1)));
    }

    @Test
    void 모두_로그아웃하면_이_기기도_끝난다() throws Exception {
        call(HttpMethod.DELETE, PATH, pc).andExpect(status().isOk());

        call(HttpMethod.GET, PATH, pc).andExpect(status().isUnauthorized());
        call(HttpMethod.GET, PATH, phone).andExpect(status().isUnauthorized());
        assertThat(store.findAll(me)).isEmpty();
    }

    @Test
    void 로그인하지_않으면_볼_수_없다() throws Exception {
        mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mockMvc.perform(delete(PATH)).andExpect(status().isUnauthorized());
    }

    private ResultActions list(String token) throws Exception {
        return call(HttpMethod.GET, PATH, token).andExpect(status().isOk());
    }

    private ResultActions call(HttpMethod method, String path, String token) throws Exception {
        return mockMvc.perform(MockMvcRequestBuilders.request(method, path)
                .header("Authorization", "Bearer " + token));
    }

    private void lastUsed(String token, Instant at) {
        redis.opsForHash().put("auth:session:" + sid(token), "lastUsedAt", Long.toString(at.getEpochSecond()));
    }

    private String sid(String token) {
        return jwt.parseApi(token).sid();
    }
}
