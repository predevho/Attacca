package com.back.support;

import static org.mockito.Mockito.mock;

import com.back.domain.member.email.EmailCodeStore;
import com.back.domain.member.email.EmailPurpose;
import com.back.domain.member.email.VerifiedEmail;
import com.back.domain.member.entity.MemberIdentity;
import com.back.global.security.PasswordAttempts;
import com.back.global.security.jwt.JwtProperties;
import com.back.global.security.jwt.JwtProvider;
import com.back.global.security.session.SessionProperties;
import com.back.global.security.session.SessionProperties.Lifetime;
import com.back.global.security.session.SessionStore;
import com.back.global.security.token.TokenIssuer;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

/** 스프링 전체를 띄우지 않는 테스트에서 쓴다. 세션 저장은 하지 않는다. */
public final class TestTokens {

    private TestTokens() {
    }

    public static JwtProvider jwtProvider() {
        return new JwtProvider(new JwtProperties(
                "test-secret-key-that-is-long-enough-for-hs256-0123456789", 1_800_000L), Clock.systemUTC());
    }

    /** 횟수를 세지 않는다. */
    public static PasswordAttempts passwordAttempts() {
        return new PasswordAttempts(null) {
            @Override
            public <T> Optional<T> check(String target, Supplier<Optional<T>> verify) {
                return verify.get();
            }
        };
    }

    /** 이메일을 그대로 증표로 받는다. */
    public static EmailCodeStore emailCodes() {
        return new EmailCodeStore(null, null, null) {
            @Override
            public VerifiedEmail readTicket(EmailPurpose purpose, String ticket) {
                return new VerifiedEmail(MemberIdentity.email(ticket), "");
            }
        };
    }

    public static TokenIssuer issuer() {
        return new TokenIssuer(jwtProvider(), mock(SessionStore.class),
                new SessionProperties(new Lifetime(Duration.ofDays(7), Duration.ofDays(14))),
                memberId -> Optional.empty(), Clock.systemUTC());
    }
}
