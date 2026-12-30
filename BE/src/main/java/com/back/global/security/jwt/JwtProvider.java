package com.back.global.security.jwt;

import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Component;

/**
 * JWT 발급·파싱. HS256, self-issued.
 *
 * <p>access, refresh, 온보딩 티켓, 소셜 연결 티켓, 탈퇴 취소 티켓이 같은 키를 쓰므로 받을 때 반드시 종류({@code type})를 확인한다.
 */
@Component
public class JwtProvider {

    private static final String ACCESS = "access";
    private static final String ONBOARDING = "onboarding";
    private static final String REFRESH = "refresh";
    private static final String SOCIAL_LINK = "social_link";
    private static final String WITHDRAWAL_CANCEL = "withdrawal_cancel";

    private static final Duration LINK_TICKET_EXPIRY = Duration.ofMinutes(10);
    private static final Duration WITHDRAWAL_TICKET_EXPIRY = Duration.ofMinutes(10);
    private static final Duration ONBOARDING_TICKET_EXPIRY = Duration.ofMinutes(10);
    private static final String LOGGED_IN_AT = "auth_time";

    private final SecretKey key;
    private final Duration accessTokenExpiry;
    private final Clock clock;

    public JwtProvider(JwtProperties properties, Clock clock) {
        this.key = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
        this.accessTokenExpiry = Duration.ofMillis(properties.accessTokenExpiry());
        this.clock = clock;
    }

    /** @param sessionEnd 세션이 끝나는 시각. access가 세션보다 오래 살지 않게 한다 */
    public String createAccessToken(Long userId, String sid, Instant sessionEnd) {
        Instant byExpiry = clock.instant().plus(accessTokenExpiry);
        return builder(userId, ACCESS, byExpiry.isBefore(sessionEnd) ? byExpiry : sessionEnd)
                .claim("sid", sid)
                .compact();
    }

    /** 같은 초에 두 번 만들어도 다른 토큰이 되도록 고유 ID를 넣는다. */
    public String createRefreshToken(Long userId, String sid, Instant loggedInAt, Instant expiresAt) {
        return builder(userId, REFRESH, expiresAt)
                .id(UUID.randomUUID().toString())
                .claim("sid", sid)
                .claim(LOGGED_IN_AT, loggedInAt.getEpochSecond())
                .compact();
    }

    public String createOnboardingTicket(Long userId) {
        return builder(userId, ONBOARDING, clock.instant().plus(ONBOARDING_TICKET_EXPIRY)).compact();
    }

    /** 비밀번호를 확인할 때까지 소셜 신원을 이어 간다. 이 티켓만으로는 아무것도 할 수 없다. */
    public String createLinkTicket(SocialLinkClaims link) {
        return builder(link.memberId(), SOCIAL_LINK, clock.instant().plus(LINK_TICKET_EXPIRY))
                .claim("provider", link.provider())
                .claim("providerUserId", link.providerUserId())
                .compact();
    }

    public SocialLinkClaims parseLinkTicket(String ticket) {
        try {
            Claims claims = parse(ticket);
            if (!SOCIAL_LINK.equals(claims.get("type", String.class))) {
                throw new BusinessException(ErrorCode.OAUTH_LINK_EXPIRED);
            }
            return new SocialLinkClaims(Long.valueOf(claims.getSubject()),
                    claims.get("provider", String.class), claims.get("providerUserId", String.class));
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.OAUTH_LINK_EXPIRED, e);
        }
    }

    /** 본인 확인을 마친 회원이 탈퇴를 취소할지 정할 때까지 쓴다. */
    public String createWithdrawalTicket(WithdrawalClaims withdrawal) {
        return builder(withdrawal.memberId(), WITHDRAWAL_CANCEL, clock.instant().plus(WITHDRAWAL_TICKET_EXPIRY))
                .claim("withdrawalId", withdrawal.withdrawalId())
                .claim("passwordVersion", withdrawal.passwordVersion())
                .compact();
    }

    public WithdrawalClaims parseWithdrawalTicket(String ticket) {
        try {
            Claims claims = parse(ticket);
            if (!WITHDRAWAL_CANCEL.equals(claims.get("type", String.class))) {
                throw new BusinessException(ErrorCode.WITHDRAWAL_TICKET_EXPIRED);
            }
            return new WithdrawalClaims(Long.valueOf(claims.getSubject()),
                    claims.get("withdrawalId", String.class), claims.get("passwordVersion", String.class));
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.WITHDRAWAL_TICKET_EXPIRED, e);
        }
    }

    private JwtBuilder builder(Long userId, String type, Instant expiresAt) {
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("type", type)
                .issuedAt(Date.from(clock.instant()))
                .expiration(Date.from(expiresAt))
                .signWith(key);
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .clock(() -> Date.from(clock.instant()))
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /** refresh를 확인한다. 만료, 서명 오류, 다른 종류의 토큰은 모두 "다시 로그인"으로 답한다. */
    public RefreshClaims parseRefresh(String token) {
        try {
            Claims claims = parse(token);
            String sid = claims.get("sid", String.class);
            Long loggedInAt = claims.get(LOGGED_IN_AT, Long.class);
            if (!REFRESH.equals(claims.get("type", String.class)) || sid == null || loggedInAt == null) {
                throw new BusinessException(ErrorCode.REVOKED_TOKEN);
            }
            return new RefreshClaims(Long.valueOf(claims.getSubject()), sid, Instant.ofEpochSecond(loggedInAt));
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.REVOKED_TOKEN, e);
        }
    }

    /**
     * API 요청의 토큰을 확인한다. access와 온보딩 티켓만 받는다.
     *
     * <p>여기서는 토큰 자체만 본다. 로그인이 끝났는지는 {@code AccessTokenAuthenticator}가 확인한다.
     */
    public ApiClaims parseApi(String token) {
        try {
            Claims claims = parse(token);
            Long memberId = Long.valueOf(claims.getSubject());
            String type = claims.get("type", String.class);
            String sid = claims.get("sid", String.class);
            if (ONBOARDING.equals(type)) {
                return new ApiClaims(memberId, null);
            }
            if (!ACCESS.equals(type) || sid == null) {
                throw new BusinessException(ErrorCode.UNSUPPORTED_TOKEN);
            }
            return new ApiClaims(memberId, sid);
        } catch (ExpiredJwtException e) {
            throw new BusinessException(ErrorCode.EXPIRED_TOKEN, e);
        } catch (SignatureException e) {
            throw new BusinessException(ErrorCode.INVALID_SIGNATURE, e);
        } catch (UnsupportedJwtException e) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_TOKEN, e);
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.MALFORMED_TOKEN, e);
        }
    }
}
