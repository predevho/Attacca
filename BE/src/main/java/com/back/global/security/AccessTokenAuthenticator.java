package com.back.global.security;

import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.security.jwt.ApiClaims;
import com.back.global.security.jwt.JwtProvider;
import com.back.global.security.session.SessionChecker;
import com.back.global.security.session.SessionChecker.Result;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;

/**
 * 토큰을 지금도 받아 줄지 정한다. HTTP 요청과 채팅 연결이 같은 기준을 쓴다.
 *
 * <p>서명만 보면 로그아웃·탈퇴한 뒤에도 access가 끝날 때까지 통과한다. 그래서 로그인 세션과 회원을 매번 확인하고,
 * 권한도 토큰이 아니라 지금의 회원 정보에서 읽는다.
 */
@Component
@RequiredArgsConstructor
public class AccessTokenAuthenticator {

    /** 가입을 마치지 않은 회원의 권한. 가입 완료에 필요한 API만 쓸 수 있다. */
    public static final String ONBOARDING_ROLE = "ONBOARDING";
    private static final SimpleGrantedAuthority ONBOARDING_AUTHORITY =
            new SimpleGrantedAuthority("ROLE_" + ONBOARDING_ROLE);

    private final JwtProvider jwtProvider;
    private final SessionChecker sessionChecker;
    private final MemberAccessProvider memberAccessProvider;

    /** @return principal은 회원 ID, details는 로그인 세션 ID(온보딩 티켓이면 null) */
    public Authentication authenticate(String token) {
        ApiClaims claims = jwtProvider.parseApi(token);
        if (!claims.onboardingTicket()
                && sessionChecker.check(claims.sid(), claims.memberId()) == Result.ENDED) {
            throw new BusinessException(ErrorCode.REVOKED_TOKEN);
        }
        MemberAccess member = findMember(claims.memberId())
                .orElseThrow(() -> new BusinessException(ErrorCode.REVOKED_TOKEN));
        if (claims.onboardingTicket() && member.onboardingComplete()) {
            throw new BusinessException(ErrorCode.REVOKED_TOKEN); // 이미 쓴 티켓
        }
        SimpleGrantedAuthority authority = member.onboardingComplete()
                ? new SimpleGrantedAuthority(member.role().authority())
                : ONBOARDING_AUTHORITY;
        var authentication = new UsernamePasswordAuthenticationToken(
                claims.memberId(), null, List.of(authority));
        authentication.setDetails(claims.sid());
        return authentication;
    }

    /** 가입을 마친 회원의 로그인만 받는다. */
    public Authentication authenticateMember(String token) {
        Authentication authentication = authenticate(token);
        if (isOnboarding(authentication)) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN_TYPE);
        }
        return authentication;
    }

    public static boolean isOnboarding(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().contains(ONBOARDING_AUTHORITY);
    }

    private Optional<MemberAccess> findMember(Long memberId) {
        try {
            return memberAccessProvider.findActive(memberId);
        } catch (DataAccessException | TransactionException e) {
            // 401로 답하면 화면이 로그인이 끝난 것으로 알고 쿠키를 지운다.
            throw new BusinessException(ErrorCode.TOKEN_STORE_UNAVAILABLE, e);
        }
    }
}
