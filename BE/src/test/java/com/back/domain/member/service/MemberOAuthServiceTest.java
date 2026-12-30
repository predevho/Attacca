package com.back.domain.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.domain.member.dto.response.TokenPairResponse;
import com.back.domain.member.entity.Member;
import com.back.domain.member.entity.OAuthProvider;
import com.back.domain.member.entity.SocialAccount;
import com.back.domain.member.oauth.OAuthClient;
import com.back.domain.member.oauth.OAuthUserInfo;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.repository.SocialAccountRepository;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.security.jwt.JwtProvider;
import com.back.global.security.jwt.SocialLinkClaims;
import com.back.support.TestTokens;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@DataJpaTest
class MemberOAuthServiceTest {

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private com.back.domain.member.repository.MemberConsentRepository consentRepository;
    @Autowired
    private SocialAccountRepository socialAccountRepository;

    private final JwtProvider jwtProvider = TestTokens.jwtProvider();
    private final FakeOAuthClient fakeClient = new FakeOAuthClient();
    private final com.back.global.security.token.TokenIssuer tokenIssuer =
            TestTokens.issuer();
    private MemberOAuthService service;

    @BeforeEach
    void setUp() {
        service = new MemberOAuthService(memberRepository, socialAccountRepository,
                new MemberLogin(jwtProvider, tokenIssuer, java.time.Clock.systemDefaultZone()),
                List.of(fakeClient), jwtProvider,
                new LoginPasswordVerifier(memberRepository, new BCryptPasswordEncoder(4), TestTokens.passwordAttempts()));
    }

    @Test
    void newSocialUser_receivesOnboardingTicketInsteadOfNormalTokens() {
        fakeClient.next = new OAuthUserInfo("kakao-1", "new@attacca.com", true);

        TokenPairResponse tokens = service.oauthLogin(OAuthProvider.KAKAO, "code", "https://app/cb", null);

        assertThat(tokens.accessToken()).isNull();
        assertThat(tokens.refreshSession()).isNull();
        assertThat(tokens.isNewMember()).isTrue();
        assertThat(tokens.onboardingTicket()).isNotBlank();
        Member created = memberRepository.findByEmail("new@attacca.com").orElseThrow();
        assertThat(created.getLoginId()).isNull();
        assertThat(created.getPassword()).isNull();
        assertThat(created.isOnboardingComplete()).isFalse();
        assertThat(consentRepository.findByMemberIdOrderByAgreedAtDesc(created.getId())).isEmpty();
        assertThat(socialAccountRepository.findByProviderAndProviderUserId(OAuthProvider.KAKAO, "kakao-1"))
                .isPresent();
    }

    @Test
    void completedSocialAccount_logsInWithoutOnboarding() {
        Member member = memberRepository.save(Member.createSocial("s@attacca.com", "기존소셜"));
        member.completeOnboarding();
        socialAccountRepository.save(SocialAccount.create(member, OAuthProvider.KAKAO, "kakao-1"));
        fakeClient.next = new OAuthUserInfo("kakao-1", "s@attacca.com", true);

        service.oauthLogin(OAuthProvider.KAKAO, "code", "https://app/cb", null);

        assertThat(socialAccountRepository.findAll()).hasSize(1);
        assertThat(memberRepository.findAll()).hasSize(1);
        assertThat(service.oauthLogin(OAuthProvider.KAKAO, "code", "https://app/cb", null)
                .isNewMember()).isFalse();
    }

    @Test
    void incompleteSocialAccount_requiresOnboardingAgain() {
        Member member = memberRepository.save(Member.createSocial("pending@attacca.com", "가입중"));
        socialAccountRepository.save(SocialAccount.create(member, OAuthProvider.KAKAO, "kakao-pending"));
        fakeClient.next = new OAuthUserInfo("kakao-pending", "pending@attacca.com", true);

        TokenPairResponse tokens = service.oauthLogin(OAuthProvider.KAKAO, "code", "https://app/cb", null);

        assertThat(tokens.isNewMember()).isTrue();
    }

    @Test
    void 이메일이_같은_회원이_있으면_연결하지도_로그인시키지도_않고_연결_티켓만_준다() {
        Member member = memberRepository.save(Member.createLocal("jazzman", "pw", "same@attacca.com", "재즈맨"));
        fakeClient.next = new OAuthUserInfo("kakao-9", "Same@Attacca.com", true);

        TokenPairResponse tokens = service.oauthLogin(OAuthProvider.KAKAO, "code", "https://app/cb", null);

        assertThat(tokens.accessToken()).isNull();
        assertThat(tokens.refreshSession()).isNull();
        assertThat(tokens.onboardingTicket()).isNull();
        assertThat(jwtProvider.parseLinkTicket(tokens.linkTicket()))
                .isEqualTo(new SocialLinkClaims(member.getId(), "KAKAO", "kakao-9"));
        assertThat(memberRepository.findAll()).hasSize(1);
        assertThat(socialAccountRepository.findAll()).isEmpty();
    }

    @Test
    void 이메일이_같은_회원에게_비밀번호가_없으면_안내만_한다() {
        memberRepository.save(Member.createSocial("same@attacca.com", "재즈맨"));
        fakeClient.next = new OAuthUserInfo("kakao-9", "same@attacca.com", true);

        assertThatThrownBy(() -> service.oauthLogin(OAuthProvider.KAKAO, "code", "https://app/cb", null))
                .extracting("errorCode").isEqualTo(ErrorCode.OAUTH_LINK_REQUIRED);

        assertThat(memberRepository.findAll()).hasSize(1);
        assertThat(socialAccountRepository.findAll()).isEmpty();
    }

    @Test
    void 이미_연결된_소셜_계정은_회원_이메일이_달라도_로그인한다() {
        Member member = memberRepository.save(Member.createLocal("jazzman", "pw", "old@attacca.com", "재즈맨"));
        socialAccountRepository.save(SocialAccount.create(member, OAuthProvider.KAKAO, "kakao-9"));
        fakeClient.next = new OAuthUserInfo("kakao-9", "new@attacca.com", true);

        assertThat(service.oauthLogin(OAuthProvider.KAKAO, "code", "https://app/cb", null).accessToken()).isNotBlank();
    }

    @Test
    void unverifiedEmail_throwsOauthEmailUnverified() {
        fakeClient.next = new OAuthUserInfo("kakao-2", "x@attacca.com", false);

        assertThatThrownBy(() -> service.oauthLogin(OAuthProvider.KAKAO, "code", "https://app/cb", null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.OAUTH_EMAIL_UNVERIFIED);
    }

    @Test
    void unverifiedEmailMatchingExistingMember_isRejectedAndNotLinked() {
        memberRepository.save(Member.createLocal("victim", "pw", "victim@attacca.com", "피해자"));
        fakeClient.next = new OAuthUserInfo("kakao-attacker", "victim@attacca.com", false);

        assertThatThrownBy(() -> service.oauthLogin(OAuthProvider.KAKAO, "code", "https://app/cb", null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.OAUTH_EMAIL_UNVERIFIED);

        assertThat(memberRepository.findAll()).hasSize(1);
        assertThat(socialAccountRepository.findAll()).isEmpty();
    }

    @Test
    void 닉네임을_정하기_전의_이름은_회원이_쓸_수_있는_길이보다_길다() {
        fakeClient.next = new OAuthUserInfo("kakao-3", "b@attacca.com", true);

        service.oauthLogin(OAuthProvider.KAKAO, "code", "https://app/cb", null);

        Member created = memberRepository.findByEmail("b@attacca.com").orElseThrow();
        assertThat(created.getNickname()).hasSizeGreaterThan(20);
    }

    /** 외부 HTTP 없이 정해진 OAuthUserInfo 를 반환하는 테스트 더블. */
    static class FakeOAuthClient implements OAuthClient {
        OAuthUserInfo next;

        @Override
        public OAuthProvider provider() {
            return OAuthProvider.KAKAO;
        }

        @Override
        public OAuthUserInfo fetch(String code, String redirectUri) {
            return next;
        }
    }
}
