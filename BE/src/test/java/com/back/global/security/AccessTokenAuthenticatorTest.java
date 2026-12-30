package com.back.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.global.exception.ErrorCode;
import com.back.global.security.jwt.JwtProvider;
import com.back.global.security.session.SessionChecker;
import com.back.global.security.session.SessionChecker.Result;
import com.back.global.security.session.SessionStore;
import com.back.support.TestLogin;
import com.back.support.TestTokens;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** 토큰을 지금도 받아 줄지 정하는 규칙. HTTP와 채팅 연결이 이 규칙을 함께 쓴다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccessTokenAuthenticatorTest {

    private static final String ANY_API = "/api/v1/chat/rooms";

    @Autowired AccessTokenAuthenticator authenticator;
    @Autowired JwtProvider jwt;
    @Autowired SessionStore sessions;
    @Autowired MemberRepository members;
    @Autowired TestLogin testLogin;
    @Autowired MockMvc mockMvc;

    private Long memberId;
    private String token;

    @BeforeEach
    void setUp() {
        memberId = save();
        token = testLogin.accessToken(memberId);
    }

    @Test
    void 로그인한_회원은_통과하고_어느_로그인인지_알_수_있다() throws Exception {
        Authentication authentication = authenticator.authenticateMember(token);

        assertThat(authentication.getPrincipal()).isEqualTo(memberId);
        assertThat(authentication.getDetails()).isEqualTo(sid(token));
        assertThat(authentication.getAuthorities()).extracting("authority").containsExactly("ROLE_USER");
        call(token).andExpect(status().isOk());
    }

    @Test
    void 로그아웃한_기기의_access는_만료_전이라도_바로_막힌다() throws Exception {
        String otherDevice = testLogin.accessToken(memberId);

        sessions.revoke(sid(token), memberId);

        assertRejected(token, ErrorCode.REVOKED_TOKEN);
        call(otherDevice).andExpect(status().isOk());

        sessions.revokeAll(memberId);
        assertRejected(otherDevice, ErrorCode.REVOKED_TOKEN);
    }

    @Test
    void 없는_로그인이나_남의_로그인을_적은_토큰은_막는다() throws Exception {
        Long other = save();

        assertRejected(jwt.createAccessToken(memberId, UUID.randomUUID().toString(), Instant.MAX),
                ErrorCode.REVOKED_TOKEN);
        assertRejected(jwt.createAccessToken(other, sid(token), Instant.MAX), ErrorCode.REVOKED_TOKEN);
        assertRejected(jwt.createAccessToken(memberId, null, Instant.MAX), ErrorCode.UNSUPPORTED_TOKEN);
        assertRejected(jwt.createRefreshToken(memberId, sid(token), Instant.now(), Instant.now().plusSeconds(60)),
                ErrorCode.UNSUPPORTED_TOKEN);
    }

    @Test
    void 탈퇴했거나_없는_회원은_세션이_남아_있어도_막는다() throws Exception {
        change(Member::erase);
        assertRejected(token, ErrorCode.REVOKED_TOKEN);

        assertRejected(testLogin.accessToken(987_654_321L), ErrorCode.REVOKED_TOKEN);
    }

    @Test
    void 탈퇴를_신청한_회원은_세션이_남아_있어도_막는다() throws Exception {
        change(member -> member.requestWithdrawal(java.time.LocalDateTime.now()));
        assertRejected(token, ErrorCode.REVOKED_TOKEN);
    }

    @Test
    void 권한이_바뀌면_다시_로그인하지_않아도_바로_따른다() throws Exception {
        mockMvc.perform(get("/api/admin/verifications").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        change(Member::promoteToAdmin);

        assertThat(authenticator.authenticate(token).getAuthorities())
                .extracting("authority").containsExactly("ROLE_ADMIN");
    }

    @Test
    void 온보딩_티켓은_가입을_마치면_더_쓸_수_없고_채팅에는_쓸_수_없다() {
        Long signingUp = members.save(Member.createSocial(unique() + "@test.com", unique())).getId();
        String ticket = jwt.createOnboardingTicket(signingUp);

        assertThat(AccessTokenAuthenticator.isOnboarding(authenticator.authenticate(ticket))).isTrue();
        assertThatThrownBy(() -> authenticator.authenticateMember(ticket))
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_TOKEN_TYPE);

        assertThatThrownBy(() -> authenticator.authenticate(jwt.createOnboardingTicket(memberId)))
                .extracting("errorCode").isEqualTo(ErrorCode.REVOKED_TOKEN);
    }

    @Test
    void 세션_저장소에_닿지_못하면_로그인을_유지하되_회원은_확인한다() {
        SessionChecker unknown = mock(SessionChecker.class);
        given(unknown.check(any(), any())).willReturn(Result.UNKNOWN);
        JwtProvider provider = TestTokens.jwtProvider();
        String access = provider.createAccessToken(1L, "sid", Instant.MAX);

        assertThat(new AccessTokenAuthenticator(provider, unknown,
                id -> Optional.of(new MemberAccess(Role.USER, true))).authenticate(access).getPrincipal())
                .isEqualTo(1L);
        assertThatThrownBy(() -> new AccessTokenAuthenticator(provider, unknown, id -> Optional.empty())
                .authenticate(access)).extracting("errorCode").isEqualTo(ErrorCode.REVOKED_TOKEN);
    }

    @Test
    void 회원을_읽지_못하면_로그인이_끝났다고_하지_않고_503으로_답한다() {
        SessionChecker alive = mock(SessionChecker.class);
        given(alive.check(any(), any())).willReturn(Result.ALIVE);
        JwtProvider provider = TestTokens.jwtProvider();

        assertThatThrownBy(() -> new AccessTokenAuthenticator(provider, alive, id -> {
            throw new QueryTimeoutException("DB가 답하지 않는다");
        }).authenticate(provider.createAccessToken(1L, "sid", Instant.MAX)))
                .extracting("errorCode").isEqualTo(ErrorCode.TOKEN_STORE_UNAVAILABLE);
    }

    private void assertRejected(String rejected, ErrorCode expected) throws Exception {
        assertThatThrownBy(() -> authenticator.authenticateMember(rejected))
                .extracting("errorCode").isEqualTo(expected);
        call(rejected).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value(expected.name()));
    }

    private ResultActions call(String access) throws Exception {
        return mockMvc.perform(get(ANY_API).header("Authorization", "Bearer " + access));
    }

    private Long save() {
        return members.save(Member.createLocal(unique(), "pw", unique() + "@test.com", unique())).getId();
    }

    private void change(Consumer<Member> change) {
        Member member = members.findById(memberId).orElseThrow();
        change.accept(member);
        members.save(member);
    }

    private String sid(String access) {
        return jwt.parse(access).get("sid", String.class);
    }

    private static String unique() {
        return "m" + UUID.randomUUID().toString().substring(0, 12);
    }
}
