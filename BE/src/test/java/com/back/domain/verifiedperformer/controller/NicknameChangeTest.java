package com.back.domain.verifiedperformer.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.dto.request.WithdrawalRequest;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberWithdrawalService;
import com.back.domain.verifiedperformer.dto.request.GrantRequest;
import com.back.domain.verifiedperformer.entity.NicknameChangeRequest;
import com.back.domain.verifiedperformer.entity.NicknameChangeStatus;
import com.back.domain.verifiedperformer.repository.NicknameChangeRequestRepository;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import com.back.support.TestLogin;
import com.back.support.TestWithdrawals;
import com.jayway.jsonpath.JsonPath;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** 인증 연주자의 닉네임은 관리자가 승인해야 바뀐다. (DOMAIN-VERIFIED-PERFORMER-STATUTE §4.4) */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class NicknameChangeTest {

    private static final String MINE = "/api/v1/members/me/nickname-change";
    private static final String REVIEW = "/api/v1/admin/nickname-changes";

    @Autowired MockMvc mockMvc;
    @Autowired MemberRepository members;
    @Autowired NicknameChangeRequestRepository requests;
    @Autowired VerifiedPerformerService verification;
    @Autowired MemberWithdrawalService withdrawal;
    @Autowired TestWithdrawals withdrawals;
    @Autowired PasswordEncoder passwords;
    @Autowired TestLogin testLogin;

    private Member performer;
    private Member other;
    private Member admin;
    private Long verificationId;

    @BeforeEach
    void setUp() {
        performer = save("performer", "Cellist");
        other = save("other001", "다른회원");
        admin = save("admin001", "관리자");
        admin.promoteToAdmin();
        members.flush();
        verificationId = verification.grant(new GrantRequest(performer.getId(), null, "공식 이메일로 확인"), admin.getId()).id();
    }

    @Test
    void 인증_연주자는_바로_바꿀_수_없고_승인되면_바뀐다() throws Exception {
        direct(performer, "새이름").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("NICKNAME_NEEDS_APPROVAL"));

        Long id = request("새이름");
        assertThat(performer.getNickname()).as("심사하는 동안 그대로다").isEqualTo("Cellist");
        assertThat(verification.isVerified(performer.getId())).isTrue();
        as(admin, get(REVIEW)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].previousNickname").value("Cellist"))
                .andExpect(jsonPath("$.data.items[0].requestedNickname").value("새이름"));

        as(admin, post(REVIEW + "/{id}/approve", id)).andExpect(status().isOk());

        assertThat(performer.getNickname()).isEqualTo("새이름");
        assertThat(verification.isVerified(performer.getId())).isTrue();
        assertThat(requests.findById(id).orElseThrow().getDecidedBy()).isEqualTo(admin.getId());
        as(performer, get(MINE)).andExpect(jsonPath("$.data.status").value("APPROVED"));
        direct(other, "Cellist").andExpect(status().isOk());
    }

    @Test
    void 거절하면_이유를_보여_주고_이름을_푼다() throws Exception {
        Long id = request("새이름");
        as(admin, json(post(REVIEW + "/{id}/reject", id), "{\"reason\": \" \"}")).andExpect(status().isBadRequest());

        as(admin, json(post(REVIEW + "/{id}/reject", id), "{\"reason\": \"단체 이름입니다\"}")).andExpect(status().isOk());

        as(performer, get(MINE)).andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.decisionReason").value("단체 이름입니다"));
        assertThat(performer.getNickname()).isEqualTo("Cellist");
        as(admin, post(REVIEW + "/{id}/approve", id)).andExpect(status().isConflict());
        direct(other, "새이름").andExpect(status().isOk());
    }

    @Test
    void 심사_중인_이름은_대소문자만_달라도_아무도_쓸_수_없고_취소하면_풀린다() throws Exception {
        Long id = request("Maestro");
        Member second = save("second01", "둘째연주자");
        verification.grant(new GrantRequest(second.getId(), null, "공식 이메일로 확인"), admin.getId());

        direct(other, "maestro").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("NICKNAME_ALREADY_EXISTS"));
        submit(second, "MAESTRO").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("NICKNAME_ALREADY_EXISTS"));
        submit(performer, "또다른이름").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("NICKNAME_CHANGE_ALREADY_PENDING"));

        cancel(second, id).andExpect(status().isConflict());
        cancel(performer, id).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("CANCELED"));
        cancel(performer, id).andExpect(status().isConflict());
        direct(other, "maestro").andExpect(status().isOk());
    }

    @Test
    void 옛_화면의_취소는_새로_낸_신청을_건드리지_않는다() throws Exception {
        Long seen = request("새이름");
        cancel(performer, seen).andExpect(status().isOk());
        Long current = request("또다른이름");

        cancel(performer, seen).andExpect(status().isConflict());

        assertThat(find(current).getStatus()).isEqualTo(NicknameChangeStatus.PENDING);
    }

    @Test
    void 대소문자만_바꿔도_승인을_받고_같은_이름은_신청할_수_없다() throws Exception {
        submit(performer, "Cellist").andExpect(status().isBadRequest());
        submit(performer, "다른회원").andExpect(status().isConflict());

        Long id = request("CELLIST");
        as(admin, post(REVIEW + "/{id}/approve", id)).andExpect(status().isOk());
        assertThat(performer.getNickname()).isEqualTo("CELLIST");
    }

    @ParameterizedTest
    @ValueSource(strings = {"가", " ", "스물한글자를넘기는아주아주긴닉네임이라서안됩니다"})
    void 가입할_때와_같은_길이_규칙을_쓴다(String nickname) throws Exception {
        submit(performer, nickname).andExpect(status().isBadRequest());
    }

    @Test
    void 일반_회원은_신청하지_않고_심사는_관리자만_한다() throws Exception {
        submit(other, "새이름").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("NICKNAME_APPROVAL_NOT_NEEDED"));
        as(other, get(MINE)).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());

        Long id = request("새이름");
        as(performer, post(REVIEW + "/{id}/approve", id)).andExpect(status().isForbidden());
        as(admin, post(REVIEW + "/{id}/approve", Long.MAX_VALUE)).andExpect(status().isNotFound());
    }

    @Test
    void 인증이_회수되면_신청이_끝나고_바로_바꿀_수_있다() throws Exception {
        Long id = request("새이름");

        verification.revoke(verificationId, admin.getId(), "확인 불가");

        assertThat(find(id).getStatus()).isEqualTo(NicknameChangeStatus.CANCELED);
        as(admin, post(REVIEW + "/{id}/approve", id)).andExpect(status().isConflict());
        direct(performer, "새이름").andExpect(status().isOk());
    }

    @Test
    void 탈퇴를_신청하면_신청이_끝나고_취소해도_되살아나지_않는다() throws Exception {
        Long id = request("새이름");

        withdrawal.request(performer.getId(), new WithdrawalRequest("password1", null));
        performer.cancelWithdrawal();

        assertThat(find(id).getStatus()).isEqualTo(NicknameChangeStatus.CANCELED);
        direct(other, "새이름").andExpect(status().isOk());
    }

    @Test
    void 탈퇴가_확정되면_이력의_이름과_사유를_지우고_처리_기록은_남긴다() throws Exception {
        Long id = request("새이름");
        as(admin, json(post(REVIEW + "/{id}/reject", id), "{\"reason\": \"단체 이름입니다\"}")).andExpect(status().isOk());

        withdrawals.withdraw(performer.getId());

        NicknameChangeRequest erased = find(id);
        assertThat(erased.getPreviousNickname()).isNull();
        assertThat(erased.getRequestedNickname()).isNull();
        assertThat(erased.getDecisionReason()).isNull();
        assertThat(erased.getStatus()).isEqualTo(NicknameChangeStatus.REJECTED);
        assertThat(erased.getDecidedBy()).isEqualTo(admin.getId());
        assertThat(erased.getDecidedAt()).isNotNull();
    }

    private Member save(String loginId, String nickname) {
        return members.save(Member.createLocal(loginId, passwords.encode("password1"), loginId + "@attacca.com",
                nickname));
    }

    private NicknameChangeRequest find(Long id) {
        return requests.findById(id).orElseThrow();
    }

    private Long request(String nickname) throws Exception {
        String body = submit(performer, nickname).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING")).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.data.id")).longValue();
    }

    private ResultActions submit(Member member, String nickname) throws Exception {
        return as(member, json(post(MINE), body(nickname)));
    }

    private ResultActions cancel(Member member, Long id) throws Exception {
        return as(member, delete(MINE + "/{id}", id));
    }

    private ResultActions direct(Member member, String nickname) throws Exception {
        return as(member, json(patch("/api/members/me"), body(nickname)));
    }

    private String body(String nickname) throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(Map.of("nickname", nickname));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType("application/json").content(body);
    }

    private ResultActions as(Member member, MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + testLogin.accessToken(member.getId())));
    }
}
