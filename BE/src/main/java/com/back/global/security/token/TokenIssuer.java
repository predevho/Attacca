package com.back.global.security.token;

import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.security.Sha256;
import com.back.global.security.MemberAccessProvider;
import com.back.global.security.jwt.JwtProvider;
import com.back.global.security.jwt.RefreshClaims;
import com.back.global.security.session.ClientType;
import com.back.global.security.session.DeviceName;
import com.back.global.security.session.NewSession;
import com.back.global.security.session.RotateResult;
import com.back.global.security.session.SessionProperties;
import com.back.global.security.session.SessionStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 토큰 발급의 단일 지점. 로그인·소셜 로그인·가입 완료·비밀번호 변경·재발급이 모두 여기를 거친다.
 *
 * <p>refresh를 만들고 세션에 등록하지 않으면 로그인 직후 튕긴다. 둘을 한 메서드에 묶어 어긋날 수 없게 한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TokenIssuer {

    private final JwtProvider jwtProvider;
    private final SessionStore sessionStore;
    private final SessionProperties sessionProperties;
    private final MemberAccessProvider memberAccessProvider;
    private final Clock clock;

    /**
     * 새 기기 세션을 만들고 토큰을 발급한다. 회원 행을 잠그고 저장할 내용을 모두 flush한 뒤에 부른다.
     *
     * <p>잠그지 않으면 비밀번호 변경이 모든 세션을 끊은 직후에 옛 비밀번호로 확인한 로그인이 세션을 만들 수 있다.
     */
    public IssuedTokens issue(Long memberId, String userAgent) {
        ClientType clientType = ClientType.WEB;
        Instant now = now();
        Instant expiresAt = sessionProperties.of(clientType).expiresAt(now, now);
        String sid = UUID.randomUUID().toString();
        String access = jwtProvider.createAccessToken(memberId, sid, expiresAt);
        String refresh = jwtProvider.createRefreshToken(memberId, sid, now, expiresAt);

        sessionStore.create(new NewSession(sid, memberId, hash(refresh), now, expiresAt,
                now.plus(sessionProperties.of(clientType).max()), DeviceName.from(userAgent), clientType));
        revokeIfRolledBack(sid, memberId);
        return IssuedTokens.of(access, refresh, Duration.between(now, expiresAt));
    }

    /**
     * refresh를 새것으로 바꾸고 access를 다시 준다.
     *
     * <p>교체는 맨 마지막에 한다. 교체한 뒤에 실패하면 사용자는 새 refresh를 받지 못한 채 로그아웃된다.
     */
    public IssuedTokens reissue(String refreshToken) {
        RefreshClaims claims = jwtProvider.parseRefresh(refreshToken);
        memberAccessProvider.findActive(claims.memberId())
                .orElseThrow(() -> new BusinessException(ErrorCode.REVOKED_TOKEN));
        Instant now = now();
        Instant expiresAt = sessionProperties.of(ClientType.WEB).expiresAt(claims.loggedInAt(), now);
        String access = jwtProvider.createAccessToken(claims.memberId(), claims.sid(), expiresAt);
        String newRefresh = jwtProvider.createRefreshToken(
                claims.memberId(), claims.sid(), claims.loggedInAt(), expiresAt);

        RotateResult result = sessionStore.rotate(claims.sid(), claims.memberId(), claims.loggedInAt(),
                hash(refreshToken), hash(newRefresh), expiresAt);
        return switch (result) {
            case ROTATED -> IssuedTokens.of(access, newRefresh, Duration.between(now, expiresAt));
            case GRACE -> IssuedTokens.accessOnly(access);
            case REUSED, INVALID -> throw new BusinessException(ErrorCode.REVOKED_TOKEN);
        };
    }

    /** 이 기기의 로그인을 끝낸다. 이미 끝났거나 알아볼 수 없는 토큰이면 할 일이 없다. */
    public void logout(String refreshToken) {
        RefreshClaims claims;
        try {
            claims = jwtProvider.parseRefresh(refreshToken);
        } catch (BusinessException e) {
            return;
        }
        sessionStore.revoke(claims.sid(), claims.memberId());
    }

    /** DB가 되돌려지면 아무도 토큰을 받지 못한 세션이 남는다. */
    private void revokeIfRolledBack(String sid, Long memberId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_ROLLED_BACK) {
                    return;
                }
                try {
                    sessionStore.revoke(sid, memberId);
                } catch (RuntimeException e) {
                    log.warn("되돌려진 로그인의 세션을 지우지 못했습니다. memberId={}", memberId, e);
                }
            }
        });
    }

    /** JWT와 Redis의 만료는 초 단위다. 둘이 같은 값을 쓰도록 처음부터 초로 맞춘다. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.SECONDS);
    }

    private static String hash(String token) {
        return Sha256.hex(token);
    }
}
