package com.back.domain.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.global.security.Sha256;
import com.back.global.security.token.TokenIssuer;
import com.back.support.TestMail;
import com.back.support.TestWithdrawals;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** 이메일 확인 코드로 가입하고 비밀번호를 재설정한다. 저장된 뒤의 동작까지 보려고 테스트를 트랜잭션으로 묶지 않는다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EmailCodeTest {

    private static final String SIGNUP = "SIGNUP";
    private static final String RESET = "PASSWORD_RESET";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper json;
    @Autowired TestMail mail;
    @Autowired MemberRepository members;
    @Autowired TestWithdrawals withdrawals;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired TokenIssuer tokenIssuer;
    @Autowired StringRedisTemplate redis;

    private String id;
    private String email;

    @BeforeEach
    void setUp() {
        id = "e" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        email = id + "@attacca.com";
        // 다른 테스트가 쓴 서버 전체 횟수를 지운다.
        redis.delete(redis.keys("auth:email:minute:*"));
        redis.delete(redis.keys("auth:email:hour:*"));
    }

    @Test
    void 코드를_확인한_이메일로_가입하고_로그인한다() throws Exception {
        send(SIGNUP, "  " + email.toUpperCase() + " ").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.expiresIn").value(600))
                .andExpect(jsonPath("$.data.resendAfter").value(60));
        String ticket = ticket(SIGNUP);

        signup(ticket, id, id).andExpect(status().isOk()).andExpect(jsonPath("$.data.email").value(email));

        login("validpass1").andExpect(status().isOk());
        signup(ticket, id + "2", id + "2").andExpect(jsonPath("$.error.code").value("EMAIL_TICKET_EXPIRED"));
    }

    @Test
    void 가입에_실패하면_같은_증표로_고쳐서_다시_낼_수_있다() throws Exception {
        members.save(Member.createLocal("t" + id, "x", "t" + email, "t" + id));
        String ticket = mail.signupTicket(email);

        signup(ticket, id, "t" + id).andExpect(status().isConflict());
        signup(ticket, id, id).andExpect(status().isOk());
    }

    @Test
    void 이미_가입한_이메일이면_화면에는_똑같이_답하고_메일로만_알린다() throws Exception {
        saveLocal();
        String joined = body(send(SIGNUP, email));
        String fresh = body(send(SIGNUP, "n" + email));

        assertThat(joined).isEqualTo(fresh);
        assertThat(mail.to(email)).singleElement().satisfies(sent -> assertThat(sent.text())
                .contains("이미 있습니다").doesNotContain(id + " 입니다").doesNotContainPattern("\\d{6}\n"));
        assertThat(body(verify(SIGNUP, email, "123456"))).isEqualTo(body(verify(SIGNUP, "x" + email, "123456")));
    }

    @Test
    void 코드는_한_번만_쓸_수_있고_다섯_번_틀리면_맞는_코드도_안_된다() throws Exception {
        send(SIGNUP, email);
        String code = mail.lastCode(email);
        for (int i = 0; i < 5; i++) {
            verify(SIGNUP, email, wrong(code)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("EMAIL_CODE_INVALID"));
        }
        verify(SIGNUP, email, code).andExpect(jsonPath("$.error.code").value("EMAIL_CODE_INVALID"));

        skipWait();
        send(SIGNUP, email);
        String next = mail.lastCode(email);
        verify(SIGNUP, email, next).andExpect(status().isOk());
        verify(SIGNUP, email, next).andExpect(status().isBadRequest());
    }

    @Test
    void 다시_받으면_앞_코드는_쓸_수_없다() throws Exception {
        send(SIGNUP, email);
        String first = mail.lastCode(email);
        skipWait();
        do {
            send(SIGNUP, email).andExpect(status().isOk());
            skipWait();
        } while (mail.lastCode(email).equals(first));

        verify(SIGNUP, email, first).andExpect(status().isBadRequest());
        verify(SIGNUP, email, mail.lastCode(email)).andExpect(status().isOk());
    }

    @Test
    void 가입용_코드와_증표는_재설정에_쓸_수_없다() throws Exception {
        send(SIGNUP, email);
        verify(RESET, email, mail.lastCode(email)).andExpect(status().isBadRequest());

        reset(mail.signupTicket(email), "newpassword").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("EMAIL_TICKET_EXPIRED"));
    }

    @Test
    void 일분에_한_번_하루에_열_번까지만_보낸다() throws Exception {
        send(RESET, email).andExpect(status().isOk()); // 없는 이메일도 똑같이 센다
        send(SIGNUP, email).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.message").value("메일을 너무 자주 요청했습니다. 60초 뒤에 다시 시도해 주세요."));
        for (int i = 0; i < 9; i++) {
            skipWait();
            send(SIGNUP, email).andExpect(status().isOk());
        }
        skipWait();
        send(SIGNUP, email).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.message").value("메일을 너무 자주 요청했습니다. 24시간 뒤에 다시 시도해 주세요."));
        assertThat(mail.to(email)).hasSize(9);
    }

    @Test
    void 서버_전체_한도에_닿으면_그_용도만_막는다() throws Exception {
        redis.opsForValue().set("auth:email:minute:SIGNUP", "20");

        send(SIGNUP, email).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("MAIL_UNAVAILABLE"));
        send(RESET, email).andExpect(status().isOk());
    }

    @Test
    void 메일이_밀렸으면_가입한_이메일이든_아니든_똑같이_거절하고_받은_코드와_횟수를_그대로_둔다() throws Exception {
        saveLocal();
        send(RESET, email);
        String code = mail.lastCode(email);
        skipWait();
        mail.setFull(true);
        try {
            String joined = body(send(RESET, email).andExpect(status().isServiceUnavailable()));
            assertThat(body(send(RESET, "n" + email).andExpect(status().isServiceUnavailable()))).isEqualTo(joined);
        } finally {
            mail.setFull(false);
        }

        verify(RESET, email, code).andExpect(status().isOk());
        send(RESET, email).andExpect(status().isOk());
    }

    @Test
    void 메일_제목에는_코드를_적지_않는다() throws Exception {
        saveLocal();
        send(RESET, email);
        send(SIGNUP, "n" + email);

        assertThat(mail.to(email).getLast().subject()).doesNotContainPattern("\\d");
        assertThat(mail.to("n" + email).getLast().subject()).doesNotContainPattern("\\d");
    }

    @Test
    void 비밀번호를_재설정하면_모든_기기에서_로그아웃되고_틀린_횟수도_지워진다() throws Exception {
        Long memberId = saveLocal();
        tokenIssuer.issue(memberId, null);
        for (int i = 0; i < 10; i++) {
            login("wrongpassword");
        }
        login("oldpassword").andExpect(status().isTooManyRequests());

        send(RESET, email);
        assertThat(mail.to(email).getLast().text()).contains("아이디는 " + id);
        String ticket = ticket(RESET);
        reset(ticket, "short").andExpect(status().isBadRequest());
        reset(ticket, "newpassword").andExpect(status().isOk());

        assertThat(redis.hasKey("auth:session:member:" + memberId)).isFalse();
        login("oldpassword").andExpect(status().isUnauthorized());
        login("newpassword").andExpect(status().isOk());
        reset(ticket, "otherpassword").andExpect(jsonPath("$.error.code").value("EMAIL_TICKET_EXPIRED"));
    }

    @Test
    void 코드를_받은_뒤_비밀번호가_바뀌었거나_탈퇴했으면_재설정할_수_없다() throws Exception {
        Long memberId = saveLocal();
        send(RESET, email);
        Member member = members.findById(memberId).orElseThrow();
        member.changePassword(passwordEncoder.encode("changedpass"));
        members.save(member);

        reset(ticket(RESET), "newpassword").andExpect(jsonPath("$.error.code").value("EMAIL_TICKET_EXPIRED"));

        skipWait();
        send(RESET, email);
        String ticket = ticket(RESET);
        withdrawals.withdraw(memberId);
        reset(ticket, "newpassword").andExpect(jsonPath("$.error.code").value("EMAIL_TICKET_EXPIRED"));
    }

    @Test
    void 재설정은_소셜_회원에게_로그인_방법을_알리고_없는_이메일에는_보내지_않으며_답은_모두_같다() throws Exception {
        members.save(Member.createSocial(email, id));
        String social = body(send(RESET, email));
        String missing = body(send(RESET, "n" + email));

        assertThat(social).isEqualTo(missing);
        assertThat(mail.to(email)).singleElement()
                .satisfies(sent -> assertThat(sent.subject()).contains("카카오로 로그인"));
        assertThat(mail.to("n" + email)).isEmpty();
    }

    @Test
    void 코드와_이메일을_그대로_저장하지_않는다() throws Exception {
        send(SIGNUP, email);

        Map<Object, Object> saved = redis.opsForHash().entries("auth:email:code:SIGNUP:" + Sha256.hex(email));
        assertThat(saved).isNotEmpty();
        assertThat(saved.values()).doesNotContain(mail.lastCode(email));
        assertThat(redis.keys("*" + id + "*")).isEmpty();
        assertThat(redis.getExpire("auth:email:code:SIGNUP:" + Sha256.hex(email))).isBetween(590L, 600L);
    }

    @Test
    void 형식이_틀린_요청은_받지_않는다() throws Exception {
        send(SIGNUP, "not-an-email").andExpect(status().isBadRequest());
        send("OTHER", email).andExpect(status().isBadRequest());
        verify(SIGNUP, email, "12345").andExpect(status().isBadRequest());
    }

    private void skipWait() {
        redis.delete("auth:email:wait:" + Sha256.hex(email));
    }

    private String ticket(String purpose) throws Exception {
        return json.readTree(body(verify(purpose, email, mail.lastCode(email)))).path("data").path("emailTicket").asText();
    }

    private Long saveLocal() {
        return members.save(Member.createLocal(id, passwordEncoder.encode("oldpassword"), email, id)).getId();
    }

    private ResultActions send(String purpose, String to) throws Exception {
        return call("/email-codes", Map.of("email", to, "purpose", purpose));
    }

    private ResultActions verify(String purpose, String of, String code) throws Exception {
        return call("/email-codes/verify", Map.of("email", of, "purpose", purpose, "code", code));
    }

    private ResultActions signup(String ticket, String loginId, String nickname) throws Exception {
        return call("/signup", Map.of("emailTicket", ticket, "loginId", loginId, "password", "validpass1",
                "nickname", nickname, "agreedTerms", true, "agreedPrivacy", true));
    }

    private ResultActions reset(String ticket, String password) throws Exception {
        return call("/password-reset", Map.of("emailTicket", ticket, "newPassword", password));
    }

    private ResultActions login(String password) throws Exception {
        return call("/login", Map.of("loginId", id, "password", password));
    }

    private ResultActions call(String path, Map<String, ?> body) throws Exception {
        return mockMvc.perform(post("/api/auth" + path).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private static String wrong(String code) {
        return code.equals("000000") ? "000001" : "000000";
    }
}
