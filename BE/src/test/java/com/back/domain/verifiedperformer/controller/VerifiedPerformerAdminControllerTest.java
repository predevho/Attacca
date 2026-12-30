package com.back.domain.verifiedperformer.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.verifiedperformer.dto.request.ApplyRequest;
import com.back.domain.verifiedperformer.entity.VerificationStatus;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import com.back.support.TestLogin;
import com.back.support.TestVerification;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** 어드민용 인증 연주자 심사 API. 권한(ROLE_ADMIN)과 심사 전이를 검증한다. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class VerifiedPerformerAdminControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private TestLogin testLogin;
    @Autowired
    private VerifiedPerformerService service;

    private Long memberId;
    private String adminBearer;
    private String userBearer;

    @BeforeEach
    void setUp() {
        Member member = memberRepository.save(
                Member.createLocal("applicant", "pw", "applicant@attacca.com", "신청자"));
        memberId = member.getId();
        adminBearer = "Bearer " + testLogin.adminToken();
        userBearer = "Bearer " + testLogin.accessToken(memberId);
    }

    private Long newPendingApplicationId() {
        return service.apply(memberId, new ApplyRequest("사유", List.of("https://a.com/1"), true)).id();
    }

    @Test
    void 일반_회원은_어드민_목록에_접근할_수_없다() throws Exception {
        mockMvc.perform(get("/api/v1/admin/verified-performers/applications")
                        .header("Authorization", userBearer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.resultCode").value("403-01"));
    }

    @Test
    void 어드민은_상태별_신청_목록을_조회한다() throws Exception {
        newPendingApplicationId();

        mockMvc.perform(get("/api/v1/admin/verified-performers/applications")
                        .param("status", "PENDING")
                        .header("Authorization", adminBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].status").value("PENDING"));
    }

    @Test
    void 확인한_코드와_내용을_적어_승인하고_신청자에게는_내용을_보이지_않는다() throws Exception {
        Long id = newPendingApplicationId();
        String code = service.getMyLatestApplication(memberId).ownershipCode().code();

        approve(id, "{\"ownershipCode\": \"" + code + "\"}").andExpect(status().isBadRequest());
        approve(id, "{\"checkedEvidence\": \"인스타그램 소개에서 확인\"}").andExpect(status().isBadRequest());
        approve(id, "{\"ownershipCode\": \"" + code + "\", \"checkedEvidence\": \"인스타그램 소개에서 확인\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.ownershipCode").doesNotExist());

        mockMvc.perform(get("/api/v1/admin/verified-performers/applications").param("status", "APPROVED")
                        .header("Authorization", adminBearer))
                .andExpect(jsonPath("$.data.items[0].checkedEvidence").value("인스타그램 소개에서 확인"));
        mockMvc.perform(get("/api/v1/verified-performers/applications/me").header("Authorization", userBearer))
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.checkedEvidence").doesNotExist());
    }

    private org.springframework.test.web.servlet.ResultActions approve(Long id, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/admin/verified-performers/applications/" + id + "/approve")
                .header("Authorization", adminBearer).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void 거절은_사유가_필수다() throws Exception {
        Long id = newPendingApplicationId();

        mockMvc.perform(post("/api/v1/admin/verified-performers/applications/" + id + "/reject")
                        .header("Authorization", adminBearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.resultCode").value("400-01"));
    }

    @Test
    void 없는_신청_승인은_404() throws Exception {
        mockMvc.perform(post("/api/v1/admin/verified-performers/applications/999999/approve")
                        .header("Authorization", adminBearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ownershipCode\": \"c\", \"checkedEvidence\": \"확인\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.resultCode").value("404-04"));
    }

    @Test
    void 어드민_직접지정은_APPROVED를_만든다() throws Exception {
        mockMvc.perform(post("/api/v1/admin/verified-performers/grant")
                        .header("Authorization", adminBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"memberId\": " + memberId + ", \"reason\": \"우수\", \"checkedEvidence\": \"공식 이메일\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        // 직접지정으로 인증 상태가 반영된다.
        org.assertj.core.api.Assertions.assertThat(service.isVerified(memberId)).isTrue();
    }

    @Test
    void 어드민이_철회하면_REVOKED가_된다() throws Exception {
        Long id = newPendingApplicationId();
        TestVerification.approve(service, memberId, 9999L);

        mockMvc.perform(post("/api/v1/admin/verified-performers/applications/" + id + "/revoke")
                        .header("Authorization", adminBearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"허위\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(VerificationStatus.REVOKED.name()));
    }

    /**
     * 심사 목록은 신청자가 누구인지 보여줘야 한다.
     * 닉네임 없이 memberId만 내려주면 어드민은 "회원 #9"만 보고 승인/거절을 눌러야 한다.
     */
    @Test
    void 심사_목록은_신청자_표시정보를_담는다() throws Exception {
        newPendingApplicationId();

        mockMvc.perform(get("/api/v1/admin/verified-performers/applications")
                        .header("Authorization", adminBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].memberId").value(memberId))
                .andExpect(jsonPath("$.data.items[0].applicant.nickname").value("신청자"))
                .andExpect(jsonPath("$.data.items[0].applicant.verified").value(false))
                .andExpect(jsonPath("$.data.items[0].ownershipCode.code").isNotEmpty())
                .andExpect(jsonPath("$.data.nextCursor").isEmpty());
    }
}
