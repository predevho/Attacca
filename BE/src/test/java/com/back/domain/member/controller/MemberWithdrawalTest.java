package com.back.domain.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.dto.request.LoginRequest;
import com.back.domain.member.dto.request.PasswordResetRequest;
import com.back.domain.member.dto.request.SocialLinkRequest;
import com.back.domain.member.dto.request.UpdateNicknameRequest;
import com.back.domain.member.dto.request.WithdrawalRequest;
import com.back.domain.member.dto.response.TokenPairResponse;
import com.back.domain.member.email.EmailCodeService;
import com.back.domain.member.email.EmailPurpose;
import com.back.domain.member.entity.Member;
import com.back.domain.member.entity.OAuthProvider;
import com.back.domain.member.entity.SocialAccount;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.repository.SocialAccountRepository;
import com.back.domain.member.service.AdminBootstrap;
import com.back.domain.member.service.MemberEraser;
import com.back.domain.member.service.MemberLogin;
import com.back.domain.member.service.MemberOAuthService;
import com.back.domain.member.service.MemberProfileService;
import com.back.domain.member.service.MemberQueryService;
import com.back.domain.member.service.MemberService;
import com.back.domain.member.service.MemberWithdrawalService;
import com.back.domain.member.service.PasswordResetService;
import com.back.domain.member.service.WithdrawalScheduler;
import com.back.domain.verifiedperformer.dto.request.ApplyRequest;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import com.back.global.exception.ErrorCode;
import com.back.global.security.Role;
import com.back.global.security.jwt.JwtProvider;
import com.back.global.security.jwt.SocialLinkClaims;
import com.back.global.security.token.IssuedTokens;
import com.back.global.security.token.TokenIssuer;
import com.back.support.LockWaits;
import com.back.support.TestMail;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/** 탈퇴 신청, 취소, 확정 (DOMAIN-MEMBER-STATUTE §3.6). 저장된 뒤의 동작과 경합까지 보려고 트랜잭션으로 묶지 않는다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MemberWithdrawalTest {

    private static final String PASSWORD = "oldpassword";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper json;
    @Autowired TestMail mail;
    @Autowired MemberRepository members;
    @Autowired SocialAccountRepository socialAccounts;
    @Autowired MemberService memberService;
    @Autowired MemberOAuthService oauthService;
    @Autowired MemberWithdrawalService withdrawals;
    @Autowired MemberProfileService profiles;
    @Autowired MemberQueryService queries;
    @Autowired PasswordResetService resets;
    @Autowired EmailCodeService emailCodes;
    @Autowired MemberLogin memberLogin;
    @Autowired WithdrawalScheduler scheduler;
    @Autowired TokenIssuer tokenIssuer;
    @Autowired JwtProvider jwt;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate jdbc;
    @Autowired VerifiedPerformerService verification;
    @Autowired TransactionTemplate transaction;
    @Autowired MeterRegistry meters;
    @MockitoSpyBean MemberEraser eraser;

    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private String id;
    private String email;
    private Long memberId;

    @BeforeEach
    void setUp() {
        id = "w" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        email = id + "@attacca.com";
        memberId = members.save(Member.createLocal(id, passwordEncoder.encode(PASSWORD), email, id)).getId();
        redis.delete(redis.keys("auth:email:minute:*"));
        redis.delete(redis.keys("auth:email:hour:*"));
    }

    @AfterEach
    void cleanUp() {
        executor.shutdownNow();
        // 다른 시험의 정리 작업이 이 회원을 고르지 않게 한다.
        jdbc.update("update member set withdrawal_requested_at = null, withdrawal_id = null");
    }

    // --- 신청 ---

    @Test
    void 신청하면_모든_기기에서_바로_로그아웃되고_취소_기한을_메일로_알린다() throws Exception {
        IssuedTokens phone = tokenIssuer.issue(memberId, null);
        IssuedTokens laptop = tokenIssuer.issue(memberId, null);

        requestWithdrawal(phone.accessToken(), Map.of("password", PASSWORD)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deadline").isNotEmpty());

        me(phone.accessToken()).andExpect(status().isUnauthorized());
        me(laptop.accessToken()).andExpect(status().isUnauthorized());
        assertError(() -> tokenIssuer.reissue(laptop.refreshToken()), ErrorCode.REVOKED_TOKEN);
        assertThat(redis.hasKey("auth:session:member:" + memberId)).isFalse();
        assertThat(mail.to(email)).singleElement()
                .satisfies(sent -> assertThat(sent.text()).contains("까지 로그인하면 탈퇴를 취소할 수 있습니다"));
        Member saved = member();
        assertThat(saved.getEmail()).as("기한까지는 지우지 않는다").isEqualTo(email);
        assertThat(saved.isWithdrawn()).isFalse();
    }

    @Test
    void 비밀번호가_틀리면_신청되지_않고_열_번이면_막는다() throws Exception {
        String token = tokenIssuer.issue(memberId, null).accessToken();
        for (int i = 0; i < 10; i++) {
            requestWithdrawal(token, Map.of("password", "wrongpassword")).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("CURRENT_PASSWORD_MISMATCH"));
        }
        requestWithdrawal(token, Map.of("password", PASSWORD)).andExpect(status().isTooManyRequests());

        assertThat(member().isWithdrawalRequested()).isFalse();
        me(token).andExpect(status().isOk());
    }

    @Test
    void 비밀번호가_있는_회원은_코드로_확인할_수_없고_로그인하지_않으면_신청할_수_없다() throws Exception {
        String token = tokenIssuer.issue(memberId, null).accessToken();

        requestWithdrawal(token, Map.of("code", "123456")).andExpect(status().isBadRequest());
        requestWithdrawal(token, Map.of()).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/members/me/withdrawal/code").header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/members/me/withdrawal").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        assertThat(mail.to(email)).isEmpty();
    }

    @Test
    void 소셜_회원은_이메일_코드로_확인한다() throws Exception {
        Long social = saveSocial();
        String token = tokenIssuer.issue(social, null).accessToken();
        requestWithdrawal(token, Map.of("password", PASSWORD)).andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/members/me/withdrawal/code").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.resendAfter").value(60));
        String code = mail.lastCode("s" + email);
        requestWithdrawal(token, Map.of("code", code.equals("000000") ? "000001" : "000000"))
                .andExpect(jsonPath("$.error.code").value("EMAIL_CODE_INVALID"));
        requestWithdrawal(token, Map.of("code", code)).andExpect(status().isOk());

        assertThat(members.findById(social).orElseThrow().isWithdrawalRequested()).isTrue();
    }

    @Test
    void 로그인하지_않은_요청으로는_탈퇴_코드를_보내거나_확인할_수_없다() throws Exception {
        saveSocial();
        emailCodes.sendForWithdrawal(members.findByEmail("s" + email).orElseThrow().getId());
        String code = mail.lastCode("s" + email);

        api("/email-codes", Map.of("email", "s" + email, "purpose", "WITHDRAWAL")).andExpect(status().isBadRequest());
        api("/email-codes/verify", Map.of("email", "s" + email, "purpose", "WITHDRAWAL", "code", code))
                .andExpect(status().isBadRequest());
        assertThat(mail.to("s" + email)).hasSize(1);
    }

    @Test
    void 안내_메일을_보내지_못해도_신청은_된다() {
        mail.setFull(true);
        try {
            withdrawals.request(memberId, new WithdrawalRequest(PASSWORD, null));
        } finally {
            mail.setFull(false);
        }
        assertThat(member().isWithdrawalRequested()).isTrue();
    }

    // --- 유예 중 ---

    @Test
    void 유예_중에_로그인하면_토큰_대신_취소_티켓을_받고_취소하면_다시_쓸_수_있다() throws Exception {
        requestNow();

        TokenPairResponse login = login(PASSWORD);
        assertThat(login.accessToken()).isNull();
        assertThat(login.refreshSession()).isNull();
        assertThat(login.withdrawalDeadline()).isBetween(
                LocalDateTime.now().plusDays(7).minusMinutes(1), LocalDateTime.now().plusDays(7));
        me(login.withdrawalTicket()).andExpect(status().isUnauthorized());

        String access = json.readTree(cancel(login.withdrawalTicket()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data").path("accessToken").asText();

        me(access).andExpect(status().isOk());
        assertThat(member().isActive()).isTrue();
        assertThat(login(PASSWORD).accessToken()).isNotBlank();
        cancel(login.withdrawalTicket()).andExpect(jsonPath("$.error.code").value("WITHDRAWAL_TICKET_EXPIRED"));
    }

    @Test
    void 취소하고_다시_신청하면_앞_티켓은_쓸_수_없다() throws Exception {
        requestNow();
        String first = login(PASSWORD).withdrawalTicket();
        withdrawals.cancel(first, null);
        requestNow();

        cancel(first).andExpect(status().isUnauthorized());
        cancel(login(PASSWORD).withdrawalTicket()).andExpect(status().isOk());
    }

    @Test
    void 유예_중에_비밀번호를_재설정할_수_있고_신청과_옛_비밀번호로_받은_티켓은_구분된다() throws Exception {
        requestNow();
        String stolen = login(PASSWORD).withdrawalTicket();
        emailCodes.send(EmailPurpose.PASSWORD_RESET, email);
        String ticket = emailCodes.verify(EmailPurpose.PASSWORD_RESET, email, mail.lastCode(email));
        resets.reset(new PasswordResetRequest(ticket, "newpassword"));

        assertThat(member().isWithdrawalRequested()).as("재설정은 취소가 아니다").isTrue();
        cancel(stolen).andExpect(status().isUnauthorized());
        cancel(login("newpassword").withdrawalTicket()).andExpect(status().isOk());
    }

    @Test
    void 유예_중에는_새_카카오_계정을_연결하지_않는다() {
        requestNow();
        String link = jwt.createLinkTicket(new SocialLinkClaims(memberId, "KAKAO", "k-" + id));

        TokenPairResponse result = oauthService.link(new SocialLinkRequest(link, PASSWORD), null);

        assertThat(result.withdrawalTicket()).isNotBlank();
        assertThat(socialAccounts.findMemberId(OAuthProvider.KAKAO, "k-" + id)).isEmpty();
    }

    @Test
    void 유예_중인_회원은_검색에서_빠지지만_쓴_글의_이름은_그대로다() {
        requestNow();

        assertThat(queries.searchDisplaysByNickname(id, -1L, 10)).isEmpty();
        assertThat(queries.findDisplaysByIds(java.util.Set.of(memberId)).get(memberId).nickname()).isEqualTo(id);
    }

    @Test
    void 유예_중인_회원은_관리자로_올리지_않는다() {
        requestNow();
        transaction.executeWithoutResult(status -> new AdminBootstrap(members, List.of(id)).promoteAll());
        assertThat(member().getRole()).isEqualTo(Role.USER);
    }

    @Test
    void 다른_종류의_티켓으로는_취소할_수_없다() throws Exception {
        requestNow();
        for (String wrong : List.of("garbage", jwt.createOnboardingTicket(memberId))) {
            cancel(wrong).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("WITHDRAWAL_TICKET_EXPIRED"));
        }
    }

    // --- 기한 ---

    @Test
    void 정확히_칠일이_되면_아직_지우지_않았어도_취소하거나_재설정할_수_없다() throws Exception {
        requestNow();
        String ticket = login(PASSWORD).withdrawalTicket();
        LocalDateTime requested = member().getWithdrawalRequestedAt();
        assertThat(member().isWithdrawalDue(requested.plusDays(7).minusNanos(1000))).isFalse();
        assertThat(member().isWithdrawalDue(requested.plusDays(7))).isTrue();
        emailCodes.send(EmailPurpose.PASSWORD_RESET, email);
        String reset = emailCodes.verify(EmailPurpose.PASSWORD_RESET, email, mail.lastCode(email));

        requestedDaysAgo(7);

        api("/login", Map.of("loginId", id, "password", PASSWORD)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("WITHDRAWAL_IN_PROGRESS"));
        cancel(ticket).andExpect(jsonPath("$.error.code").value("WITHDRAWAL_IN_PROGRESS"));
        assertError(() -> resets.reset(new PasswordResetRequest(reset, "newpassword")),
                ErrorCode.WITHDRAWAL_IN_PROGRESS);

        for (EmailPurpose purpose : List.of(EmailPurpose.SIGNUP, EmailPurpose.PASSWORD_RESET)) {
            redis.delete("auth:email:wait:" + com.back.global.security.Sha256.hex(email));
            emailCodes.send(purpose, email);
            assertThat(mail.to(email).getLast().subject()).contains("탈퇴를 처리하고 있습니다");
        }
    }

    @Test
    void 기한이_지난_회원만_지우고_같은_이메일로_다시_가입할_수_있다() {
        requestNow();
        scheduler.eraseDue();
        assertThat(member().isWithdrawn()).isFalse();

        requestedDaysAgo(7);
        scheduler.eraseDue();

        Member erased = member();
        assertThat(erased.isWithdrawn()).isTrue();
        assertThat(erased.isWithdrawalRequested()).isFalse();
        assertThat(erased.getPassword()).isNull();
        assertThat(erased.getEmail()).endsWith("@attacca.invalid");
        assertError(() -> login(PASSWORD), ErrorCode.LOGIN_FAILED);
        members.saveAndFlush(Member.createLocal(id, "x", email, id));
    }

    @Test
    void 한_명을_지우지_못해도_나머지는_지우고_실패를_센다() {
        Long other = members.save(Member.createLocal("o" + id, "x", "o" + email, "o" + id)).getId();
        requestedDaysAgo(8);
        jdbc.update("update member set withdrawal_requested_at = now() - interval '9 days', withdrawal_id = 'x' where id = ?", other);
        doThrow(new IllegalStateException("실패")).when(eraser).erase(eq(memberId), any());
        double before = meters.counter("member.withdrawal.failed").count();

        scheduler.eraseDue();

        assertThat(member().isWithdrawn()).isFalse();
        assertThat(members.findById(other).orElseThrow().isWithdrawn()).isTrue();
        assertThat(meters.counter("member.withdrawal.failed").count()).isEqualTo(before + 1);
        requestedDaysAgo(9);
        assertThat(meters.get("member.withdrawal.overdue").gauge().value()).isEqualTo(1);
    }

    // --- 경합 ---

    @Test
    void 신청하는_사이에_시작한_로그인과_닉네임_저장은_신청을_지나치지_않는다() throws Exception {
        List<Future<?>> waiting = transaction.execute(status -> {
            requestNow();
            List<Future<?>> started = List.of(
                    executor.submit(() -> login(PASSWORD)),
                    executor.submit(() -> profiles.updateNickname(memberId, new UpdateNicknameRequest("n" + id, true, true))));
            await(2);
            return started;
        });

        assertThat(((TokenPairResponse) waiting.get(0).get()).accessToken()).isNull();
        org.assertj.core.api.Assertions.assertThatThrownBy(waiting.get(1)::get).cause()
                .extracting("errorCode").isEqualTo(ErrorCode.MEMBER_NOT_FOUND);
        assertThat(member().getNickname()).isEqualTo(id);
        assertThat(redis.hasKey("auth:session:member:" + memberId)).isFalse();
    }

    @Test
    void 취소하는_사이에_시작한_정리_작업은_회원을_지우지_않는다() throws Exception {
        requestNow();
        String ticket = login(PASSWORD).withdrawalTicket();
        LocalDateTime later = LocalDateTime.now().plusDays(1);

        Future<Boolean> erase = transaction.execute(status -> {
            withdrawals.cancel(ticket, null);
            Future<Boolean> started = executor.submit(() -> eraser.erase(memberId, later));
            await(1);
            return started;
        });

        assertThat(erase.get()).isFalse();
        assertThat(member().isActive()).isTrue();
    }

    @Test
    void 신청하는_사이에_시작한_관리자_승격은_신청을_지나치지_않는다() throws Exception {
        Future<?> promotion = transaction.execute(status -> {
            requestNow();
            Future<?> started = executor.submit(() -> transaction.executeWithoutResult(
                    inner -> new AdminBootstrap(members, List.of(id)).promoteAll()));
            await(1);
            return started;
        });

        promotion.get();
        assertThat(member().getRole()).isEqualTo(Role.USER);
    }

    @Test
    void 신청하는_사이에_시작한_인증_승인은_신청을_지나치지_않는다() throws Exception {
        verification.apply(memberId, new ApplyRequest("경력", List.of(), true));
        Future<?> approval = transaction.execute(status -> {
            requestNow();
            Future<?> started = executor.submit(() -> com.back.support.TestVerification.approve(verification, memberId, 99L));
            await(1);
            return started;
        });

        org.assertj.core.api.Assertions.assertThatThrownBy(approval::get).cause()
                .extracting("errorCode").isEqualTo(ErrorCode.MEMBER_NOT_FOUND);
        assertThat(verification.isVerified(memberId)).isFalse();
    }

    @Test
    void 두_서버가_같은_회원을_지워도_한_번만_처리한다() throws Exception {
        requestedDaysAgo(8);
        LocalDateTime now = LocalDateTime.now();
        Future<Boolean> second = transaction.execute(status -> {
            assertThat(eraser.erase(memberId, now)).isTrue();
            Future<Boolean> started = executor.submit(() -> eraser.erase(memberId, now));
            await(1);
            return started;
        });
        assertThat(second.get()).isFalse();
    }

    private void await(int count) {
        try {
            LockWaits.await(jdbc, count);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private Long saveSocial() {
        Member social = Member.createSocial("s" + email, "s" + id);
        social.completeOnboarding();
        members.save(social);
        socialAccounts.save(SocialAccount.create(social, OAuthProvider.KAKAO, "s-" + id));
        return social.getId();
    }

    private Member member() {
        return members.findById(memberId).orElseThrow();
    }

    private void requestNow() {
        withdrawals.request(memberId, new WithdrawalRequest(PASSWORD, null));
    }

    private void requestedDaysAgo(int days) {
        jdbc.update("update member set withdrawal_requested_at = ?, withdrawal_id = coalesce(withdrawal_id, 'x') where id = ?",
                LocalDateTime.now().minusDays(days), memberId);
    }

    private TokenPairResponse login(String password) {
        return memberService.login(new LoginRequest(id, password), null);
    }

    private static void assertError(ThrowingCallable call, ErrorCode code) {
        org.assertj.core.api.Assertions.assertThatThrownBy(call).extracting("errorCode").isEqualTo(code);
    }

    private ResultActions requestWithdrawal(String token, Map<String, ?> body) throws Exception {
        return mockMvc.perform(post("/api/members/me/withdrawal").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private ResultActions me(String token) throws Exception {
        return mockMvc.perform(get("/api/members/me").header("Authorization", "Bearer " + token));
    }

    private ResultActions cancel(String ticket) throws Exception {
        return api("/withdrawal/cancel", Map.of("withdrawalTicket", ticket));
    }

    private ResultActions api(String path, Map<String, ?> body) throws Exception {
        return mockMvc.perform(post("/api/auth" + path).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }
}
