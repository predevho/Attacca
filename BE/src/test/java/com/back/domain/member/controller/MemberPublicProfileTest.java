package com.back.domain.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.dto.request.UpdateProfileRequest;
import com.back.domain.member.entity.Instrument;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberProfileService;
import com.back.domain.member.service.MemberQueryService;
import com.back.domain.verifiedperformer.dto.request.ApplyRequest;
import com.back.domain.verifiedperformer.dto.request.GrantRequest;
import com.back.domain.verifiedperformer.entity.VerificationApplication;
import com.back.domain.verifiedperformer.entity.VerificationStatus;
import com.back.domain.verifiedperformer.repository.VerificationApplicationRepository;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import com.back.support.TestLogin;
import com.back.support.TestVerification;
import com.back.support.TestWithdrawals;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** 다른 회원의 프로필을 누가 볼 수 있는가 (DOMAIN-MEMBER-STATUTE §3.2). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class MemberPublicProfileTest {

    private static final long ADMIN = 99L;

    @Autowired MockMvc mockMvc;
    @Autowired MemberRepository members;
    @Autowired MemberProfileService profiles;
    @Autowired MemberQueryService queries;
    @Autowired VerifiedPerformerService verification;
    @Autowired VerificationApplicationRepository applications;
    @Autowired TestWithdrawals withdrawals;
    @Autowired TestLogin testLogin;

    private Member performer;
    private String viewer;

    @BeforeEach
    void setUp() {
        performer = members.save(Member.createLocal("performer", "pw", "performer@attacca.com", "연주자"));
        profiles.updateMyProfile(performer.getId(),
                new UpdateProfileRequest(List.of(Instrument.VIOLA, Instrument.CELLO), "실내악을 합니다"));
        viewer = "Bearer " + testLogin.accessToken(
                members.save(Member.createLocal("viewer01", "pw", "viewer@attacca.com", "보는사람")).getId());
    }

    @Test
    void 일반_회원의_프로필은_로그인해야_본다() throws Exception {
        asMember().andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nickname").value("연주자"))
                .andExpect(jsonPath("$.data.verified").value(false))
                .andExpect(jsonPath("$.data.instruments[0].code").value("CELLO"))
                .andExpect(jsonPath("$.data.bio").value("실내악을 합니다"));

        mockMvc.perform(get("/api/members/{id}/profile", performer.getId())).andExpect(status().isUnauthorized());
        assertHiddenFromGuests();
    }

    @Test
    void 동의하고_인증된_연주자의_프로필은_누구나_보고_정해진_항목만_나간다() throws Exception {
        Long application = apply();
        assertHiddenFromGuests(); // 심사 중

        TestVerification.approve(verification, performer.getId(), ADMIN);

        String body = asGuest().andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verified").value(true))
                .andReturn().getResponse().getContentAsString();
        assertThat(new com.fasterxml.jackson.databind.ObjectMapper().readTree(body).path("data").fieldNames())
                .toIterable().containsExactlyInAnyOrder(
                        "id", "nickname", "verified", "instruments", "bio", "profileImageUrl");
        assertThat(publicId()).isEqualTo(performer.getId());
        assertThat(applications.findById(application).orElseThrow().getApprovedNickname()).isEqualTo("연주자");
    }

    @Test
    void 직접_지정된_회원은_본인이_동의한_뒤에_공개된다() throws Exception {
        Long granted = verification.grant(new GrantRequest(performer.getId(), null, "공식 이메일로 확인"), ADMIN).id();
        assertHiddenFromGuests();
        assertThat(queries.findPublicDisplaysByIds(Set.of(performer.getId())).get(performer.getId()).verified())
                .as("배지는 바로 보인다").isTrue();

        String token = "Bearer " + testLogin.accessToken(performer.getId());
        agree(granted, viewer).andExpect(status().isConflict());
        assertHiddenFromGuests();
        agree(granted, token).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.agreedPublicProfile").value(true));
        asGuest().andExpect(status().isOk());
    }

    @Test
    void 화면을_연_뒤_다시_지정됐으면_옛_화면의_동의는_받지_않는다() throws Exception {
        Long seen = verification.grant(new GrantRequest(performer.getId(), null, "공식 이메일로 확인"), ADMIN).id();
        verification.revoke(seen, ADMIN, "확인 불가");
        verification.grant(new GrantRequest(performer.getId(), null, "공식 이메일로 확인"), ADMIN);

        agree(seen, "Bearer " + testLogin.accessToken(performer.getId())).andExpect(status().isConflict());
        assertHiddenFromGuests();
    }

    @Test
    void 회수되면_비공개로_돌아가고_다시_지정돼도_옛_동의를_쓰지_않는다() throws Exception {
        Long application = apply();
        TestVerification.approve(verification, performer.getId(), ADMIN);

        verification.revoke(application, ADMIN, "확인 불가");
        assertHiddenFromGuests();
        asMember().andExpect(status().isOk());

        verification.grant(new GrantRequest(performer.getId(), null, "공식 이메일로 확인"), ADMIN);
        assertHiddenFromGuests();
    }

    @Test
    void 탈퇴를_신청하면_누구에게도_보이지_않는다() throws Exception {
        apply();
        TestVerification.approve(verification, performer.getId(), ADMIN);
        performer.requestWithdrawal(LocalDateTime.now());

        asMember().andExpect(status().isNotFound());
        assertHiddenFromGuests();
        assertThat(queries.findDisplaysByIds(Set.of(performer.getId())).get(performer.getId()).hasProfile()).isFalse();
    }

    @Test
    void 가입을_마치지_않은_회원과_없는_회원은_똑같이_404다() throws Exception {
        Member signingUp = members.save(Member.createSocial("social@attacca.com", "가입중회원"));

        for (Long id : List.of(signingUp.getId(), Long.MAX_VALUE)) {
            mockMvc.perform(get("/api/members/{id}/profile", id).header("Authorization", viewer))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("MEMBER_NOT_FOUND"));
        }
        assertThat(queries.searchDisplaysByNickname("가입중", -1L, 10)).isEmpty();
    }

    @Test
    void 동의하지_않으면_신청할_수_없다() throws Exception {
        mockMvc.perform(post("/api/v1/verified-performers/applications").header("Authorization", viewer)
                        .contentType("application/json").content("{\"statement\": \"경력\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 탈퇴가_확정되면_신청_내용을_지우고_인증을_끝낸다() {
        Long application = apply();
        TestVerification.approve(verification, performer.getId(), ADMIN);

        withdrawals.withdraw(performer.getId());

        VerificationApplication erased = applications.findById(application).orElseThrow();
        assertThat(erased.getStatus()).isEqualTo(VerificationStatus.REVOKED);
        assertThat(erased.getStatement()).isNull();
        assertThat(erased.getEvidenceUrls()).isEmpty();
        assertThat(erased.getApprovedNickname()).isNull();
        assertThat(erased.getDecisionReason()).isNull();
        assertThat(erased.getDecidedBy()).isEqualTo(ADMIN);
    }

    private Long apply() {
        return verification.apply(performer.getId(),
                new ApplyRequest("10년 경력", List.of("https://a.com/1"), true)).id();
    }

    private ResultActions agree(Long application, String token) throws Exception {
        return mockMvc.perform(post("/api/v1/verified-performers/applications/{id}/public-profile-consent", application)
                .header("Authorization", token));
    }

    private Long publicId() {
        return queries.findPublicDisplaysByIds(Set.of(performer.getId())).get(performer.getId()).id();
    }

    private void assertHiddenFromGuests() throws Exception {
        asGuest().andExpect(status().isNotFound());
        assertThat(publicId()).as("목록에서도 프로필로 연결하지 않는다").isNull();
    }

    private ResultActions asGuest() throws Exception {
        return mockMvc.perform(get("/api/public/members/{id}/profile", performer.getId()));
    }

    private ResultActions asMember() throws Exception {
        return mockMvc.perform(get("/api/members/{id}/profile", performer.getId()).header("Authorization", viewer));
    }
}
