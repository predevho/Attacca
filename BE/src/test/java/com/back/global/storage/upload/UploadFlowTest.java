package com.back.global.storage.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.support.TestLogin;
import com.back.support.TestS3;
import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** 주소 받기 → 저장소에 직접 올리기 → 확인 → 프로필 사진으로 쓰기까지 실제 서버로 잇는다. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UploadFlowTest {

    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
    private static final HttpClient BROWSER = HttpClient.newHttpClient();

    @Autowired MockMvc mvc;
    @Autowired MemberRepository members;
    @Autowired TestLogin login;

    private String bearer;

    @DynamicPropertySource
    static void s3(DynamicPropertyRegistry registry) {
        TestS3.register(registry);
    }

    @BeforeEach
    void setUp() {
        Member member = members.save(Member.createLocal("uploader", "pw", "uploader@example.com", "올리는사람"));
        bearer = "Bearer " + login.accessToken(member.getId());
    }

    private String send(MockHttpServletRequestBuilder request, String body, int expectedStatus) throws Exception {
        return mvc.perform(request.header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expectedStatus)).andReturn().getResponse().getContentAsString();
    }

    @Test
    void 십_메가바이트_사진을_올려_프로필_사진으로_쓴다() throws Exception {
        byte[] photo = java.util.Arrays.copyOf(PNG_SIGNATURE, 10 * 1024 * 1024);
        String started = send(post("/api/v1/uploads"),
                "{\"name\":\"얼굴.png\",\"contentType\":\"image/png\",\"size\":" + photo.length + "}", 200);
        int id = JsonPath.read(started, "$.data.uploadId");
        Map<String, String> headers = JsonPath.read(started, "$.data.headers");
        HttpRequest.Builder upload = HttpRequest.newBuilder(URI.create(JsonPath.read(started, "$.data.url")))
                .PUT(BodyPublishers.ofByteArray(photo));
        headers.forEach(upload::header);

        send(post("/api/v1/uploads/" + id + "/complete"), "", 409); // 아직 올리지 않았다
        assertThat(BROWSER.send(upload.build(), BodyHandlers.ofString()).statusCode()).isEqualTo(200);
        send(post("/api/v1/uploads/" + id + "/complete"), "", 200);
        String changed = send(put("/api/members/me/profile/image"), "{\"uploadId\":" + id + "}", 200);

        String url = JsonPath.read(changed, "$.data.profileImageUrl");
        assertThat(BROWSER.send(HttpRequest.newBuilder(URI.create(url)).build(), BodyHandlers.ofByteArray()).body())
                .isEqualTo(photo);
    }

    @Test
    void 로그인하지_않으면_올릴_주소를_받을_수_없다() throws Exception {
        mvc.perform(post("/api/v1/uploads").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"a.png\",\"contentType\":\"image/png\",\"size\":1}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 이름이나_번호가_없으면_잘못된_입력이다() throws Exception {
        for (String body : new String[] {"{\"contentType\":\"image/png\",\"size\":1}",
                "{\"name\":\"a.png\",\"size\":1}",
                "{\"name\":\"" + "a".repeat(252) + ".png\",\"contentType\":\"image/png\",\"size\":1}"}) {
            assertThat(send(post("/api/v1/uploads"), body, 400)).contains("400-01");
        }
        mvc.perform(put("/api/members/me/profile/image").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.resultCode").value("400-01"));
    }
}
