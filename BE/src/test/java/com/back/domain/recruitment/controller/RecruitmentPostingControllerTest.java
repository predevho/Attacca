package com.back.domain.recruitment.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
class RecruitmentPostingControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired MemberRepository memberRepository;
    @Autowired TestLogin testLogin;

    private String authorBearer;
    private String otherBearer;
    private String adminBearer;

    private static final String BODY = "{\"title\":\"첼로 구함\",\"description\":\"설명\","
            + "\"parts\":[{\"instrument\":\"CELLO\",\"headcount\":2},{\"instrument\":\"VIOLA\"}],\"region\":\"11650\",\"location\":\"서울\",\"payType\":\"PAID\","
            + "\"fee\":\"회당 5만원\",\"deadline\":\"%s\"}";

    private static String futureDateTime() {
        return LocalDate.now().plusDays(7).atTime(19, 30).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    @BeforeEach
    void setUp() {
        Member author = memberRepository.save(Member.createLocal("author", "pw", "a@x.com", "작성자"));
        authorBearer = "Bearer " + testLogin.accessToken(author.getId());
        Member other = memberRepository.save(Member.createLocal("other", "pw", "o@x.com", "타인"));
        otherBearer = "Bearer " + testLogin.accessToken(other.getId());
        adminBearer = "Bearer " + testLogin.adminToken();
    }

    private String register(String bearer) throws Exception {
        String json = mockMvc.perform(post("/api/v1/recruitments").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.formatted(futureDateTime())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        // author.id(중첩) 등 다른 "id" 필드와 섞이지 않도록 첫 번째 "id"(최상위 공고 id)만 지연 매칭한다.
        return json.replaceAll(".*?\"id\":(\\d+).*", "$1");
    }

    @Test
    void 토큰_없이_등록은_401() throws Exception {
        mockMvc.perform(post("/api/v1/recruitments")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.formatted(futureDateTime())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 인증회원은_등록하고_목록에_보인다() throws Exception {
        register(authorBearer);
        mockMvc.perform(get("/api/v1/public/recruitments").param("scope", "OPEN")
                        .header("Authorization", authorBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].title").value("첼로 구함"))
                .andExpect(jsonPath("$.data.items[0].author.nickname").value("작성자"))
                .andExpect(jsonPath("$.data.items[0].closed").value(false));
    }

    @Test
    void 악기필터로_목록을_거른다() throws Exception {
        String id = register(authorBearer);
        mockMvc.perform(get("/api/v1/public/recruitments").param("scope", "OPEN").param("instrument", "CELLO")
                        .header("Authorization", authorBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(Long.parseLong(id)));
        mockMvc.perform(get("/api/v1/public/recruitments").param("scope", "OPEN").param("instrument", "VIOLIN")
                        .header("Authorization", authorBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isEmpty());
    }

    @Test
    void 지역과_보수로_목록을_거른다() throws Exception {
        String id = register(authorBearer);
        mockMvc.perform(get("/api/v1/public/recruitments").param("region", "11").param("payType", "PAID")
                        .header("Authorization", authorBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(Long.parseLong(id)))
                .andExpect(jsonPath("$.data.items[0].region.name").value("서울특별시 서초구"));
        mockMvc.perform(get("/api/v1/public/recruitments").param("region", "26").header("Authorization", authorBearer))
                .andExpect(jsonPath("$.data.items").isEmpty());
        mockMvc.perform(get("/api/v1/public/recruitments").param("payType", "FREE").header("Authorization", authorBearer))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 고를_수_있는_지역을_시도와_시군구로_준다() throws Exception {
        mockMvc.perform(get("/api/v1/public/recruitments/regions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(18))
                .andExpect(jsonPath("$.data[0].name").value("온라인"))
                .andExpect(jsonPath("$.data[2].name").value("서울특별시"))
                .andExpect(jsonPath("$.data[2].children.length()").value(25));
    }

    @Test
    void 지역이나_보수를_고르지_않으면_400() throws Exception {
        String body = "{\"title\":\"t\",\"parts\":[{\"instrument\":\"CELLO\"}],%s}";
        for (String only : new String[] {"\"region\":\"11\"", "\"payType\":\"PAID\""}) {
            mockMvc.perform(post("/api/v1/recruitments").header("Authorization", authorBearer)
                            .contentType(MediaType.APPLICATION_JSON).content(body.formatted(only)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void 모집파트_누락은_400() throws Exception {
        mockMvc.perform(post("/api/v1/recruitments").header("Authorization", authorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"t\",\"parts\":[],\"region\":\"11\",\"payType\":\"PAID\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.resultCode").value("400-01"));
    }

    @Test
    void 타인_수정은_403() throws Exception {
        String id = register(authorBearer);
        mockMvc.perform(put("/api/v1/recruitments/" + id).header("Authorization", otherBearer)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.formatted(futureDateTime())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.resultCode").value("403-01"));
    }

    @Test
    void 작성자는_마감할_수_있다() throws Exception {
        String id = register(authorBearer);
        mockMvc.perform(post("/api/v1/recruitments/" + id + "/close")
                        .header("Authorization", authorBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.closed").value(true));
    }

    @Test
    void 어드민은_타인_공고를_삭제할_수_있다() throws Exception {
        String id = register(authorBearer);
        mockMvc.perform(delete("/api/v1/recruitments/" + id).header("Authorization", adminBearer))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/recruitments/" + id).header("Authorization", authorBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.resultCode").value("404-08"));
    }
}
