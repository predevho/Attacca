package com.back.domain.chat.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class ChatRoomControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired MemberRepository memberRepository;
    @Autowired TestLogin testLogin;

    private String aliceBearer;
    private String bobBearer;
    private Long bobId;

    @BeforeEach
    void setUp() {
        Member alice = memberRepository.save(Member.createLocal("alice", "pw", "a@x.com", "앨리스"));
        aliceBearer = "Bearer " + testLogin.accessToken(alice.getId());
        Member bob = memberRepository.save(Member.createLocal("bob", "pw", "b@x.com", "밥"));
        bobId = bob.getId();
        bobBearer = "Bearer " + testLogin.accessToken(bob.getId());
    }

    private String createDirect() throws Exception {
        String body = "{\"type\":\"DIRECT\",\"participantIds\":[" + bobId + "]}";
        String json = mockMvc.perform(post("/api/v1/chat/rooms").header("Authorization", aliceBearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.replaceAll(".*?\"id\":(\\d+).*", "$1");
    }

    @Test
    void 메시지를_보내면_저장된_메시지를_답하고_이어_읽을_수_있다() throws Exception {
        String path = "/api/v1/chat/rooms/" + createDirect() + "/messages";
        String id = "0b6c0a52-6a9b-4c1e-9d6f-0c7a4d1f7e11";
        String body = "{\"clientMessageId\":\"" + id + "\",\"content\":\"안녕\"}";

        mockMvc.perform(post(path).header("Authorization", aliceBearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.clientMessageId").value(id))
                .andExpect(jsonPath("$.data.sender.nickname").value("앨리스"));
        mockMvc.perform(get(path).param("after", "0").header("Authorization", bobBearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].content").value("안녕"));
        mockMvc.perform(get(path).param("after", "0").param("cursor", "9").header("Authorization", bobBearer))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 그룹_이름이_100자를_넘으면_400() throws Exception {
        mockMvc.perform(post("/api/v1/chat/rooms").header("Authorization", aliceBearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"GROUP\",\"title\":\"" + "가".repeat(101) + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 번호가_없거나_내용이_비었거나_너무_길면_400() throws Exception {
        String path = "/api/v1/chat/rooms/" + createDirect() + "/messages";
        String id = "\"clientMessageId\":\"0b6c0a52-6a9b-4c1e-9d6f-0c7a4d1f7e11\",";
        for (String body : java.util.List.of("{\"content\":\"안녕\"}", "{" + id + "\"content\":\" \"}",
                "{" + id + "\"content\":\"" + "가".repeat(2001) + "\"}",
                "{\"clientMessageId\":\"번호\",\"content\":\"안녕\"}")) {
            mockMvc.perform(post(path).header("Authorization", aliceBearer)
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
    }

    @Test
    void 토큰_없이_방생성은_401() throws Exception {
        mockMvc.perform(post("/api/v1/chat/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"DIRECT\",\"participantIds\":[1]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 메시지를_보낸_1대1은_목록에_보이고_받는_사람은_요청함에서_본다() throws Exception {
        String id = createDirect();
        mockMvc.perform(get("/api/v1/chat/rooms").header("Authorization", aliceBearer))
                .andExpect(jsonPath("$.data.items").isEmpty());
        mockMvc.perform(post("/api/v1/chat/rooms/" + id + "/messages").header("Authorization", aliceBearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"clientMessageId\":\"0b6c0a52-6a9b-4c1e-9d6f-0c7a4d1f7e11\",\"content\":\"안녕\"}"));
        mockMvc.perform(get("/api/v1/chat/requests").header("Authorization", bobBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].displayName").value("앨리스"))
                .andExpect(jsonPath("$.data.items[0].phase").value("REQUESTED"));
        mockMvc.perform(get("/api/v1/chat/requests/count").header("Authorization", bobBearer))
                .andExpect(jsonPath("$.data.count").value(1));
        mockMvc.perform(post("/api/v1/chat/rooms/" + id + "/decline").header("Authorization", bobBearer))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/chat/rooms/" + id + "/accept").header("Authorization", bobBearer))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/chat/rooms/" + id).header("Authorization", bobBearer))
                .andExpect(jsonPath("$.data.phase").value("OPEN"))
                .andExpect(jsonPath("$.data.blockedByMe").value(false));
        for (String path : java.util.List.of("/accept", "/decline")) {
            mockMvc.perform(post("/api/v1/chat/rooms/" + id + path)).andExpect(status().isUnauthorized());
        }
        mockMvc.perform(get("/api/v1/chat/requests")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/chat/rooms").header("Authorization", aliceBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].type").value("DIRECT"))
                .andExpect(jsonPath("$.data.items[0].displayName").value("밥"));
    }

    @Test
    void 비참여자_상세조회는_403() throws Exception {
        String id = createDirect();
        Member carol = memberRepository.save(Member.createLocal("carol", "pw", "c@x.com", "캐럴"));
        String carolBearer = "Bearer " + testLogin.accessToken(carol.getId());

        mockMvc.perform(get("/api/v1/chat/rooms/" + id).header("Authorization", carolBearer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.resultCode").value("403-03"));
    }

    @Test
    void 없는_방_상세는_404() throws Exception {
        mockMvc.perform(get("/api/v1/chat/rooms/99999").header("Authorization", aliceBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.resultCode").value("404-10"));
    }

    @Test
    void DIRECT_상대_여러명이면_400_03() throws Exception {
        Member carol = memberRepository.save(Member.createLocal("carol", "pw", "c@x.com", "캐럴"));
        String body = "{\"type\":\"DIRECT\",\"participantIds\":[" + bobId + "," + carol.getId() + "]}";
        mockMvc.perform(post("/api/v1/chat/rooms").header("Authorization", aliceBearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.resultCode").value("400-03"));
    }
}
