package com.back.domain.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.domain.member.dto.request.LoginRequest;
import com.back.domain.member.dto.request.SignupRequest;
import com.back.domain.member.dto.response.SignupResponse;
import com.back.domain.member.dto.response.TokenPairResponse;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.security.Role;
import com.back.global.security.jwt.JwtProvider;
import com.back.support.TestTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@DataJpaTest
class MemberServiceTest {

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private com.back.domain.member.repository.MemberConsentRepository consentRepository;

    @Autowired
    private com.back.domain.verifiedperformer.repository.NicknameChangeRequestRepository nicknameChangeRequestRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final JwtProvider jwtProvider = TestTokens.jwtProvider();
    private final com.back.global.security.token.TokenIssuer tokenIssuer =
            TestTokens.issuer();
    private MemberService memberService;

    @BeforeEach
    void setUp() {
        memberService = new MemberService(memberRepository, TestTokens.emailCodes(), passwordEncoder,
                new LoginPasswordVerifier(memberRepository, passwordEncoder, TestTokens.passwordAttempts()),
                new MemberLogin(jwtProvider, tokenIssuer, java.time.Clock.systemDefaultZone()),
                new MemberConsentService(consentRepository),
                com.back.support.TestVerification.nicknames(memberRepository, nicknameChangeRequestRepository));
    }

    @Test
    void signup_persistsWithEncodedPassword() {
        SignupResponse res = memberService.signup(
                new SignupRequest("jazzman", "raw-password", "user@attacca.com", "재즈맨", true, true));

        assertThat(res.loginId()).isEqualTo("jazzman");
        assertThat(res.role()).isEqualTo(Role.USER);
        Member stored = memberRepository.findByLoginId("jazzman").orElseThrow();
        assertThat(stored.getPassword()).isNotEqualTo("raw-password");
        assertThat(passwordEncoder.matches("raw-password", stored.getPassword())).isTrue();
    }

    @Test
    void signup_duplicateLoginId_throws() {
        memberRepository.save(Member.createLocal("dupuser", "x", "a@attacca.com", "닉A"));
        assertThatThrownBy(() -> memberService.signup(
                new SignupRequest("dupuser", "raw-password", "b@attacca.com", "닉B", true, true)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LOGIN_ID_ALREADY_EXISTS);
    }

    @Test
    void signup_duplicateEmail_throws() {
        memberRepository.save(Member.createLocal("id1", "x", "dup@attacca.com", "닉A"));
        assertThatThrownBy(() -> memberService.signup(
                new SignupRequest("iduser2", "raw-password", "dup@attacca.com", "닉B", true, true)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.EMAIL_ALREADY_EXISTS);
    }

    @Test
    void signup_duplicateNickname_throws() {
        memberRepository.save(Member.createLocal("id1", "x", "a@attacca.com", "중복닉"));
        assertThatThrownBy(() -> memberService.signup(
                new SignupRequest("iduser2", "raw-password", "b@attacca.com", "중복닉", true, true)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NICKNAME_ALREADY_EXISTS);
    }

    @Test
    void login_validCredentials_returnsTokens() {
        memberService.signup(new SignupRequest("jazzman", "raw-password", "user@attacca.com", "재즈맨", true, true));

        TokenPairResponse tokens = memberService.login(new LoginRequest("jazzman", "raw-password"), null);

        assertThat(tokens.accessToken()).isNotBlank();
        assertThat(tokens.refreshSession()).isNotBlank();
        assertThat(jwtProvider.parse(tokens.accessToken()).get("type", String.class)).isEqualTo("access");
    }

    @Test
    void login_unknownLoginId_throwsLoginFailed() {
        assertThatThrownBy(() -> memberService.login(new LoginRequest("nobody", "raw-password"), null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LOGIN_FAILED);
    }

    @Test
    void login_socialOnlyMember_cannotLoginByLoginId_throwsLoginFailed() {
        memberRepository.save(Member.createSocial("social@attacca.com", "소셜러"));
        // 소셜 전용 회원은 loginId 가 없으므로 loginId/password 로그인 경로로는 인증할 수 없다
        assertThatThrownBy(() -> memberService.login(new LoginRequest("social@attacca.com", "raw-password"), null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LOGIN_FAILED);
    }

    @Test
    void login_wrongPassword_throwsLoginFailed() {
        memberService.signup(new SignupRequest("jazzman", "correct-password", "user@attacca.com", "재즈맨", true, true));
        assertThatThrownBy(() -> memberService.login(new LoginRequest("jazzman", "wrong-pw"), null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LOGIN_FAILED);
    }

    @Test
    void 이메일과_닉네임은_대소문자만_달라도_중복이다() {
        memberRepository.save(Member.createLocal("firstuser", "x", "kim@attacca.com", "Kim"));

        assertThatThrownBy(() -> memberService.signup(
                new SignupRequest("seconduser", "raw-password", "KIM@Attacca.com", "다른이름", true, true)))
                .extracting("errorCode").isEqualTo(ErrorCode.EMAIL_ALREADY_EXISTS);
        assertThatThrownBy(() -> memberService.signup(
                new SignupRequest("seconduser", "raw-password", "b@attacca.com", "kIM", true, true)))
                .extracting("errorCode").isEqualTo(ErrorCode.NICKNAME_ALREADY_EXISTS);
    }

    @Test
    void 이메일은_소문자로_닉네임은_쓴_모양대로_저장한다() {
        // 뒤 닉네임은 자모로 풀어쓴 "한글"이다. 맥에서 붙여 넣으면 이렇게 들어온다.
        memberService.signup(new SignupRequest("firstuser", "raw-password", "Kim@Attacca.COM",
                " Kim\u1112\u1161\u11ab\u1100\u1173\u11af ", true, true));

        Member stored = memberRepository.findByLoginId("firstuser").orElseThrow();
        assertThat(stored.getEmail()).isEqualTo("kim@attacca.com");
        assertThat(stored.getNickname()).isEqualTo("Kim한글");
    }

    @Test
    void 아이디를_대문자로_써도_로그인된다() {
        memberService.signup(
                new SignupRequest("jazzman_1", "raw-password", "user@attacca.com", "재즈맨", true, true));

        assertThat(memberService.login(new LoginRequest("Jazzman_1", "raw-password"), null).accessToken())
                .isNotBlank();
    }
}
