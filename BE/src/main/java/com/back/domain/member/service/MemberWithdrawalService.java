package com.back.domain.member.service;

import com.back.domain.member.dto.request.WithdrawalRequest;
import com.back.domain.member.dto.response.TokenPairResponse;
import com.back.domain.member.dto.response.WithdrawalResponse;
import com.back.domain.member.email.EmailCodeService;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.verifiedperformer.service.NicknameReservations;
import com.back.global.common.AfterCommit;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.mail.Mail;
import com.back.global.mail.MailProperties;
import com.back.global.mail.Mailer;
import com.back.global.security.PasswordAttempts;
import com.back.global.security.jwt.JwtProvider;
import com.back.global.security.jwt.WithdrawalClaims;
import com.back.global.security.session.SessionStore;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 탈퇴 신청과 취소. (DOMAIN-MEMBER-STATUTE §3.6)
 *
 * <p>신청하면 바로 모든 기기에서 로그아웃되고, 7일 안에 로그인하면 취소할 수 있다.
 * 기한이 지난 회원의 개인정보는 {@link MemberEraser}가 지운다.
 */
@Service
@RequiredArgsConstructor
public class MemberWithdrawalService {

    private static final DateTimeFormatter DEADLINE = DateTimeFormatter.ofPattern("yyyy년 M월 d일 HH:mm");

    private final MemberRepository memberRepository;
    private final NicknameReservations nicknameReservations;
    private final PasswordEncoder passwordEncoder;
    private final PasswordAttempts attempts;
    private final EmailCodeService emailCodes;
    private final SessionStore sessionStore;
    private final MemberLogin memberLogin;
    private final JwtProvider jwtProvider;
    private final Mailer mailer;
    private final MailProperties mailProperties;
    private final Clock clock;

    @Transactional
    public WithdrawalResponse request(Long memberId, WithdrawalRequest request) {
        Member member = verifyIdentity(memberId, request);
        member.requestWithdrawal(LocalDateTime.now(clock));
        nicknameReservations.cancelFor(memberId);
        // 저장에 실패할 것이면 기기를 끊기 전에 실패한다.
        memberRepository.flush();
        sessionStore.revokeAll(memberId);
        AfterCommit.run(() -> sendNotice(member.getEmail(), member.withdrawalDeadline()));
        return new WithdrawalResponse(member.withdrawalDeadline());
    }

    /** 신청을 없던 일로 하고 로그인시킨다. */
    @Transactional
    public TokenPairResponse cancel(String ticket, String userAgent) {
        WithdrawalClaims claims = jwtProvider.parseWithdrawalTicket(ticket);
        Member member = memberRepository.findByIdForUpdate(claims.memberId())
                .filter(Member::isWithdrawalRequested)
                .filter(found -> claims.equals(new WithdrawalClaims(
                        found.getId(), found.getWithdrawalId(), found.passwordVersion())))
                .orElseThrow(() -> new BusinessException(ErrorCode.WITHDRAWAL_TICKET_EXPIRED));
        memberLogin.requireCancellable(member);
        member.cancelWithdrawal();
        memberRepository.flush();
        return memberLogin.finish(member, userAgent);
    }

    /** 확인을 마친 회원 행을 잠가 돌려준다. */
    private Member verifyIdentity(Long memberId, WithdrawalRequest request) {
        // 비밀번호 변경과 함께 센다. 어느 쪽이든 로그인한 기기에서 현재 비밀번호를 맞혀 보는 것이다.
        if (request.password() != null) {
            return attempts.check(LoginPasswordVerifier.changeTarget(memberId),
                            () -> Optional.of(lock(memberId, true))
                                    .filter(found -> passwordEncoder.matches(request.password(), found.getPassword())))
                    .orElseThrow(() -> new BusinessException(ErrorCode.CURRENT_PASSWORD_MISMATCH));
        }
        if (request.code() == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
        Member member = lock(memberId, false);
        emailCodes.verifyForWithdrawal(memberId, member.getEmail(), request.code());
        return member;
    }

    /** 비밀번호가 있는 회원이 코드로, 없는 회원이 비밀번호로 확인하지 못하게 한다. */
    private Member lock(Long memberId, boolean withPassword) {
        Member member = memberRepository.lockActive(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.REVOKED_TOKEN));
        if (withPassword != (member.getPassword() != null)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
        return member;
    }

    /** 본인이 신청하지 않았을 때 알아채고 되돌릴 수 있게 알린다. 보내지 못해도 신청은 그대로다. */
    private void sendNotice(String email, LocalDateTime deadline) {
        try (Mailer.Slot slot = mailer.open()) {
            slot.send(new Mail(email, "[Attacca] 탈퇴를 신청했습니다",
                    deadline.format(DEADLINE) + "까지 로그인하면 탈퇴를 취소할 수 있습니다. "
                            + "그 뒤에는 계정과 개인정보를 되돌릴 수 없습니다.\n\n"
                            + "직접 신청하지 않았다면 바로 로그인해 취소하고 비밀번호를 바꿔 주세요.\n" + mailProperties.siteUrl()));
        }
    }
}
