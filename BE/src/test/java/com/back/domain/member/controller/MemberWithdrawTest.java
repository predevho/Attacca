package com.back.domain.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberConsentRepository;
import com.back.domain.member.repository.MemberRepository;
import com.back.support.TestMail;
import com.back.support.TestWithdrawals;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * 확정된 탈퇴 (DOMAIN-MEMBER-STATUTE §3.6).
 *
 * <p>핵심은 <b>사람은 지우고 글은 남긴다</b>는 것과, 지웠다면 실제로 못 돌아온다는 것이다.
 * 신청과 취소는 {@link MemberWithdrawalTest}가 본다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MemberWithdrawTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestMail mail;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private MemberConsentRepository consentRepository;

    @Autowired
    private TestWithdrawals withdrawals;

    private Long signup(String loginId, String email, String nickname) throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "loginId", loginId, "password", "goodpassword",
                                "emailTicket", mail.signupTicket(email), "nickname", nickname,
                                "agreedTerms", true, "agreedPrivacy", true))))
                .andExpect(status().isOk());
        return memberRepository.findByLoginId(loginId).orElseThrow().getId();
    }

    @Test
    @DisplayName("탈퇴하면 개인 식별 정보가 사라진다")
    void erasesIdentity() throws Exception {
        Long id = signup("leaver01", "leave@attacca.com", "떠날사람");

        withdrawals.withdraw(id);

        Member after = memberRepository.findById(id).orElseThrow();
        assertThat(after.isWithdrawn()).isTrue();
        assertThat(after.getLoginId()).isNull();
        assertThat(after.getPassword()).isNull();
        assertThat(after.getEmail()).matches("deleted-[0-9a-f]{32}@attacca[.]invalid");
        assertThat(after.getNickname()).matches("탈퇴한회원_[0-9a-f]{32}");
    }

    @Test
    void 예전_형식의_탈퇴_닉네임을_다른_회원이_써도_탈퇴된다() throws Exception {
        Long id = signup("nickname01", "nick@attacca.com", "닉네임탈퇴");
        signup("nickname02", "taken@attacca.com", "탈퇴한회원" + id);
        withdrawAndFlush(id);
    }

    @Test
    void 예전_형식의_탈퇴_이메일을_다른_회원이_써도_탈퇴된다() throws Exception {
        Long id = signup("emailuser1", "email@attacca.com", "이메일탈퇴");
        signup("emailuser2", "deleted-" + id + "@attacca.invalid", "기존회원");
        withdrawAndFlush(id);
    }

    private void withdrawAndFlush(Long id) throws Exception {
        withdrawals.withdraw(id);
        memberRepository.flush();
        assertThat(memberRepository.findById(id).orElseThrow().isWithdrawn()).isTrue();
    }

    @Test
    @DisplayName("회원 행 자체는 남는다 — 글의 작성자 참조가 끊기면 안 된다")
    void keepsTheRow() throws Exception {
        Long id = signup("keeprow01", "keep@attacca.com", "행유지");

        withdrawals.withdraw(id);

        assertThat(memberRepository.findById(id)).isPresent();
    }

    @Test
    @DisplayName("탈퇴한 아이디로는 다시 로그인할 수 없다")
    void cannotLoginAfterWithdrawal() throws Exception {
        Long id = signup("goneuser", "gone@attacca.com", "사라짐");
        withdrawals.withdraw(id);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("loginId", "goneuser", "password", "goodpassword"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.resultCode").value("401-07"));
    }

    @Test
    @DisplayName("비운 아이디를 다른 사람이 다시 쓸 수 있다")
    void freesTheLoginId() throws Exception {
        Long id = signup("reuseuser", "reuse@attacca.com", "재사용");
        withdrawals.withdraw(id);

        // loginId 를 null 로 비웠으므로 유니크 제약에 걸리지 않는다.
        assertThat(signup("reuseuser", "reuse2@attacca.com", "재사용2")).isNotEqualTo(id);
    }

    @Test
    @DisplayName("동의 이력은 남긴다")
    void keepsConsentHistory() throws Exception {
        Long id = signup("consentkeep", "ck@attacca.com", "동의유지");
        withdrawals.withdraw(id);

        // 이 표에는 개인 식별 정보가 없고, "동의를 받았는가"에 답하려면 필요하다.
        assertThat(consentRepository.findByMemberIdOrderByAgreedAtDesc(id)).hasSize(2);
    }
}
