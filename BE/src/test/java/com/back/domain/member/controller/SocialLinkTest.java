package com.back.domain.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.dto.request.SocialLinkRequest;
import com.back.domain.member.entity.Member;
import com.back.domain.member.entity.OAuthProvider;
import com.back.domain.member.entity.SocialAccount;
import com.back.domain.member.oauth.KakaoOAuthClient;
import com.back.domain.member.oauth.OAuthUserInfo;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.repository.SocialAccountRepository;
import com.back.domain.member.service.LoginPasswordVerifier;
import com.back.domain.member.service.MemberOAuthService;
import com.back.global.exception.ErrorCode;
import com.back.global.security.jwt.JwtProvider;
import com.back.global.security.jwt.SocialLinkClaims;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** 비밀번호를 여러 번 틀렸을 때와 카카오 계정을 기존 회원에 연결할 때. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SocialLinkTest {

    private static final String PASSWORD = "rightpassword";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper json;
    @Autowired MemberRepository members;
    @Autowired SocialAccountRepository socialAccounts;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JwtProvider jwt;
    @MockitoBean KakaoOAuthClient kakao;

    /** 틀린 횟수는 Redis에 남으므로 테스트마다 다른 아이디를 쓴다. */
    private String loginId;
    private String email;
    private Member member;

    @BeforeEach
    void setUp() {
        loginId = "l" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        email = loginId + "@attacca.com";
        member = members.save(Member.createLocal(loginId, passwordEncoder.encode(PASSWORD), email, loginId));
        when(kakao.provider()).thenReturn(OAuthProvider.KAKAO);
        when(kakao.fetch(any(), any())).thenReturn(new OAuthUserInfo("k-" + loginId, email, true));
    }

    @Test
    void 비밀번호를_확인하면_연결하고_로그인하며_다음부터는_카카오로_바로_들어온다() throws Exception {
        link(ticket(), PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.linkTicket").doesNotExist());

        assertThat(socialAccounts.findMemberId(OAuthProvider.KAKAO, "k-" + loginId)).contains(member.getId());
        kakaoLogin().andExpect(jsonPath("$.data.accessToken").isNotEmpty());
        login(PASSWORD).andExpect(status().isOk());
    }

    @Test
    void 같은_티켓을_두_번_보내도_한_번만_연결한다() throws Exception {
        String ticket = ticket();
        link(ticket, PASSWORD).andExpect(status().isOk());
        link(ticket, PASSWORD).andExpect(status().isOk());

        assertThat(socialAccounts.findAll().stream()
                .filter(account -> account.getMember().getId().equals(member.getId()))).hasSize(1);
    }

    @Test
    void 비밀번호가_틀리면_연결하지_않는다() throws Exception {
        link(ticket(), "wrongpassword").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.message").value("비밀번호가 올바르지 않습니다."));

        assertThat(socialAccounts.findMemberId(OAuthProvider.KAKAO, "k-" + loginId)).isEmpty();
    }

    @Test
    void 그_사이_다른_회원에_연결된_카카오_계정은_가져올_수_없다() throws Exception {
        String ticket = ticket();
        Member other = members.save(Member.createLocal("o" + loginId, "x", "o" + email, "o" + loginId));
        socialAccounts.save(SocialAccount.create(other, OAuthProvider.KAKAO, "k-" + loginId));

        link(ticket, PASSWORD).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("OAUTH_LOGIN_CONFLICT"));
    }

    @Test
    void 연결_티켓이_아니거나_탈퇴한_회원의_티켓이면_다시_시작하게_한다() throws Exception {
        String ticket = ticket();
        for (String wrong : new String[] {"garbage", jwt.createOnboardingTicket(member.getId())}) {
            link(wrong, PASSWORD).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("OAUTH_LINK_EXPIRED"));
        }
        member.erase();
        members.flush();

        link(ticket, PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("OAUTH_LINK_EXPIRED"));
    }

    @Test
    void 탈퇴한_회원의_아이디로_다른_사람이_가입했으면_그_사람에게_연결하지_않는다() throws Exception {
        // 티켓은 앞 회원의 것이고, 아이디를 읽은 직후 주인이 바뀐 상황이다.
        MemberRepository repository = org.mockito.Mockito.mock(MemberRepository.class);
        LoginPasswordVerifier verifier = org.mockito.Mockito.mock(LoginPasswordVerifier.class);
        when(repository.findLoginId(member.getId() + 1)).thenReturn(java.util.Optional.of(loginId));
        when(verifier.verify(loginId, PASSWORD)).thenReturn(java.util.Optional.of(member));
        MemberOAuthService service = new MemberOAuthService(repository, socialAccounts, null, java.util.List.of(),
                jwt, verifier);
        String ticket = jwt.createLinkTicket(new SocialLinkClaims(member.getId() + 1, "KAKAO", "k-" + loginId));

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> service.link(new SocialLinkRequest(ticket, PASSWORD), null))
                .extracting("errorCode").isEqualTo(ErrorCode.LOGIN_FAILED);
        assertThat(socialAccounts.findMemberId(OAuthProvider.KAKAO, "k-" + loginId)).isEmpty();
    }

    @Test
    void 연결_티켓으로는_API를_쓸_수_없다() throws Exception {
        String ticket = jwt.createLinkTicket(new SocialLinkClaims(member.getId(), "KAKAO", "k"));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/members/me").header("Authorization", "Bearer " + ticket))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 로그인과_연결에서_틀린_횟수를_함께_세어_열_번이면_맞는_비밀번호도_막는다() throws Exception {
        String ticket = ticket();
        for (int i = 0; i < 5; i++) {
            login("wrongpassword").andExpect(status().isUnauthorized());
            link(ticket, "wrongpassword").andExpect(status().isUnauthorized());
        }

        login(PASSWORD).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.message").value("비밀번호를 여러 번 틀렸습니다. 15분 뒤에 다시 시도해 주세요."));
        link(ticket, PASSWORD).andExpect(status().isTooManyRequests());
        // 대문자로 바꿔 써도 같은 아이디다.
        send("/api/auth/login", Map.of("loginId", loginId.toUpperCase(), "password", PASSWORD))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void 이미_연결된_카카오_로그인은_비밀번호가_막혀도_된다() throws Exception {
        link(ticket(), PASSWORD).andExpect(status().isOk());
        for (int i = 0; i < 11; i++) {
            login("wrongpassword");
        }

        kakaoLogin().andExpect(status().isOk()).andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    }

    @Test
    void 맞으면_그때까지_틀린_횟수를_지운다() throws Exception {
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 9; i++) {
                login("wrongpassword").andExpect(status().isUnauthorized());
            }
            login(PASSWORD).andExpect(status().isOk());
        }
    }

    @Test
    void 없는_아이디도_똑같이_막아_가입했는지_알_수_없다() throws Exception {
        for (int i = 0; i < 10; i++) {
            send("/api/auth/login", Map.of("loginId", "x" + loginId, "password", "wrongpassword"))
                    .andExpect(status().isUnauthorized());
        }
        send("/api/auth/login", Map.of("loginId", "x" + loginId, "password", "wrongpassword"))
                .andExpect(status().isTooManyRequests());
    }

    private String ticket() throws Exception {
        JsonNode body = json.readTree(kakaoLogin().andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(body.path("data").path("accessToken").isNull()).isTrue();
        return body.path("data").path("linkTicket").asText();
    }

    private ResultActions kakaoLogin() throws Exception {
        return send("/api/auth/oauth/kakao", Map.of("code", "c", "redirectUri", "https://app/cb"));
    }

    private ResultActions login(String password) throws Exception {
        return send("/api/auth/login", Map.of("loginId", loginId, "password", password));
    }

    private ResultActions link(String ticket, String password) throws Exception {
        return send("/api/auth/oauth/link", Map.of("linkTicket", ticket, "password", password));
    }

    private ResultActions send(String path, Map<String, String> body) throws Exception {
        return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }
}
