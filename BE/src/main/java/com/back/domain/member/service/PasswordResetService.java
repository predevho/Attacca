package com.back.domain.member.service;

import com.back.domain.member.dto.request.PasswordResetRequest;
import com.back.domain.member.email.EmailCodeStore;
import com.back.domain.member.email.EmailPurpose;
import com.back.domain.member.email.VerifiedEmail;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.EmailOwner;
import com.back.domain.member.repository.MemberRepository;
import com.back.global.common.AfterCommit;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.security.session.SessionStore;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 잊어버린 비밀번호를 새로 정한다. (DOMAIN-MEMBER-STATUTE §3.5) */
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private final EmailCodeStore emailCodes;
    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final SessionStore sessionStore;
    private final LoginPasswordVerifier passwordVerifier;
    private final Clock clock;

    /**
     * 탈퇴를 신청한 회원도 쓸 수 있다. 비밀번호를 잊었어도 로그인해 취소할 수 있어야 한다. 신청은 그대로 남는다.
     * 성공하면 모든 기기에서 로그아웃된다. 새 비밀번호로 직접 로그인하게 하고 여기서 로그인시키지는 않는다.
     */
    @Transactional
    public void reset(PasswordResetRequest request) {
        VerifiedEmail verified = emailCodes.readTicket(EmailPurpose.PASSWORD_RESET, request.emailTicket());
        Long memberId = Long.valueOf(verified.subject().split(":")[0]);
        // 코드를 보낸 뒤에 비밀번호가 바뀌었거나 탈퇴했으면 받지 않는다.
        Member member = memberRepository.findByIdForUpdate(memberId)
                .filter(found -> !found.isWithdrawn() && found.getPassword() != null)
                .filter(found -> verified.subject().equals(EmailOwner.of(found).version()))
                .orElseThrow(() -> new BusinessException(ErrorCode.EMAIL_TICKET_EXPIRED));
        if (member.isWithdrawalDue(LocalDateTime.now(clock))) {
            throw new BusinessException(ErrorCode.WITHDRAWAL_IN_PROGRESS);
        }

        member.changePassword(passwordEncoder.encode(request.newPassword()));
        // 저장에 실패할 것이면 기기를 끊기 전에 실패한다.
        memberRepository.flush();
        sessionStore.revokeAll(memberId);
        passwordVerifier.clearFailures(member);
        AfterCommit.run(() -> emailCodes.deleteTicket(request.emailTicket()));
    }
}
