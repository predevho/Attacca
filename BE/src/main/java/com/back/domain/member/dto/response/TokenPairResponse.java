package com.back.domain.member.dto.response;

import com.back.global.security.token.IssuedTokens;
import java.time.LocalDateTime;

/**
 * 로그인 결과.
 *
 * @param refreshExpiresIn refresh가 끝날 때까지 남은 초
 * @param isNewMember 닉네임과 필수 동의가 남았는가. 이때는 토큰 대신 {@code onboardingTicket}만 있다
 * @param linkTicket 같은 이메일의 회원이 있어 비밀번호를 확인하고 연결해야 할 때만 있다. 이때도 토큰은 없다
 * @param withdrawalTicket 탈퇴를 신청한 회원이면 토큰 대신 준다. 취소해야 로그인할 수 있다
 * @param withdrawalDeadline 이 시각 전까지 취소할 수 있다
 */
public record TokenPairResponse(String accessToken, String refreshSession, Long refreshExpiresIn,
        boolean isNewMember, String onboardingTicket, String linkTicket, String withdrawalTicket, LocalDateTime withdrawalDeadline) {

    public static TokenPairResponse of(IssuedTokens tokens) {
        return new TokenPairResponse(tokens.accessToken(), tokens.refreshToken(), tokens.refreshExpiresIn(),
                false, null, null, null, null);
    }

    public static TokenPairResponse onboarding(String ticket) {
        return new TokenPairResponse(null, null, null, true, ticket, null, null, null);
    }

    public static TokenPairResponse linkRequired(String ticket) {
        return new TokenPairResponse(null, null, null, false, null, ticket, null, null);
    }

    public static TokenPairResponse withdrawalRequested(String ticket, LocalDateTime deadline) {
        return new TokenPairResponse(null, null, null, false, null, null, ticket, deadline);
    }
}
