package com.back.domain.member.service;

import com.back.domain.member.dto.response.TokenPairResponse;
import com.back.domain.member.entity.Member;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.security.jwt.JwtProvider;
import com.back.global.security.jwt.WithdrawalClaims;
import com.back.global.security.token.TokenIssuer;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 본인 확인을 마친 회원에게 무엇을 줄지 정한다. 아이디 로그인과 소셜 로그인이 함께 쓴다. */
@Component
@RequiredArgsConstructor
public class MemberLogin {

    private final JwtProvider jwtProvider;
    private final TokenIssuer tokenIssuer;
    private final Clock clock;

    /** @param member 이 트랜잭션에서 잠근 회원 */
    public TokenPairResponse finish(Member member, String userAgent) {
        if (member.isWithdrawalRequested()) {
            requireCancellable(member);
            return TokenPairResponse.withdrawalRequested(jwtProvider.createWithdrawalTicket(new WithdrawalClaims(
                    member.getId(), member.getWithdrawalId(), member.passwordVersion())), member.withdrawalDeadline());
        }
        if (!member.isOnboardingComplete()) {
            return TokenPairResponse.onboarding(jwtProvider.createOnboardingTicket(member.getId()));
        }
        return TokenPairResponse.of(tokenIssuer.issue(member.getId(), userAgent));
    }

    /** 기한이 지났으면 아직 정리하지 않았어도 탈퇴한 것으로 본다. */
    void requireCancellable(Member member) {
        if (member.isWithdrawalDue(LocalDateTime.now(clock))) {
            throw new BusinessException(ErrorCode.WITHDRAWAL_IN_PROGRESS);
        }
    }
}
