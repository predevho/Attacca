package com.back.domain.member.email;

import com.back.domain.member.entity.Member;
import com.back.domain.member.entity.MemberIdentity;
import com.back.domain.member.repository.EmailOwner;
import com.back.domain.member.repository.MemberRepository;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.mail.Mail;
import com.back.global.mail.MailProperties;
import com.back.global.mail.Mailer;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 이메일 확인 코드를 보내고 확인한다.
 *
 * <p>가입한 이메일인지는 <b>메일을 받는 사람만</b> 안다. 화면에는 언제나 똑같이 답한다.
 */
@Service
@RequiredArgsConstructor
public class EmailCodeService {

    private final MemberRepository memberRepository;
    private final EmailCodeStore store;
    private final Mailer mailer;
    private final MailProperties mailProperties;
    private final Clock clock;

    /** 로그인하지 않은 사람도 부를 수 있다. */
    public void send(EmailPurpose purpose, String rawEmail) {
        requirePublic(purpose);
        String email = MemberIdentity.email(rawEmail);
        try (Mailer.Slot slot = mailer.open()) {
            store.reserve(purpose, email);
            Optional<EmailOwner> owner = memberRepository.findEmailOwner(email);
            switch (purpose) {
                case SIGNUP -> sendForSignup(slot, email, owner);
                case PASSWORD_RESET -> sendForReset(slot, email, owner);
                case WITHDRAWAL -> throw new IllegalStateException("위에서 막았다");
            }
        }
    }

    public String verify(EmailPurpose purpose, String email, String code) {
        requirePublic(purpose);
        return store.verify(purpose, MemberIdentity.email(email), code);
    }

    /** 로그인한 회원의 이메일로 탈퇴 확인 코드를 보낸다. 비밀번호가 있는 회원은 비밀번호로 확인하므로 보내지 않는다. */
    public void sendForWithdrawal(Long memberId) {
        Member member = memberRepository.findById(memberId).filter(Member::isActive)
                .orElseThrow(() -> new BusinessException(ErrorCode.REVOKED_TOKEN));
        if (member.getPassword() != null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
        String email = member.getEmail();
        try (Mailer.Slot slot = mailer.open()) {
            store.reserve(EmailPurpose.WITHDRAWAL, email);
            String code = store.createCode(EmailPurpose.WITHDRAWAL, email, memberId.toString());
            mail(slot, email, "탈퇴 확인 코드", codeText("Attacca 탈퇴를 신청하려면 아래 코드를 입력해 주세요.", code));
        }
    }

    /** 코드가 이 회원에게 보낸 것이 맞는지 확인하고 버린다. 증표를 따로 주지 않는다. */
    public void verifyForWithdrawal(Long memberId, String email, String code) {
        String ticket = store.verify(EmailPurpose.WITHDRAWAL, email, code);
        String subject = store.readTicket(EmailPurpose.WITHDRAWAL, ticket).subject();
        store.deleteTicket(ticket);
        if (!memberId.toString().equals(subject)) {
            throw new BusinessException(ErrorCode.EMAIL_CODE_INVALID);
        }
    }

    private static void requirePublic(EmailPurpose purpose) {
        if (purpose == EmailPurpose.WITHDRAWAL) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
    }

    private void sendForSignup(Mailer.Slot slot, String email, Optional<EmailOwner> owner) {
        if (owner.isEmpty()) {
            String code = store.createCode(EmailPurpose.SIGNUP, email, "");
            mail(slot, email, "가입 확인 코드", codeText("Attacca 가입을 계속하려면 아래 코드를 입력해 주세요.", code));
            return;
        }
        store.createUnusableCode(EmailPurpose.SIGNUP, email);
        if (owner.get().isWithdrawalDue(LocalDateTime.now(clock))) {
            mailWithdrawalDue(slot, email);
            return;
        }
        mail(slot, email, "이미 가입한 이메일입니다", owner.get().hasPassword()
                ? "이 이메일로 가입한 계정이 이미 있습니다. 로그인하거나, 비밀번호가 기억나지 않으면 재설정해 주세요."
                : "이 이메일은 카카오 로그인으로 이미 가입돼 있습니다. 로그인 화면에서 카카오 로그인을 눌러 주세요.");
    }

    private void sendForReset(Mailer.Slot slot, String email, Optional<EmailOwner> owner) {
        boolean due = owner.isPresent() && owner.get().isWithdrawalDue(LocalDateTime.now(clock));
        Optional<EmailOwner> resettable = owner.filter(found -> found.hasPassword() && !due);
        if (resettable.isPresent()) {
            String code = store.createCode(EmailPurpose.PASSWORD_RESET, email, resettable.get().version());
            mail(slot, email, "비밀번호 재설정 코드", codeText(
                    "아이디는 " + resettable.get().loginId() + " 입니다.\n비밀번호를 새로 정하려면 아래 코드를 입력해 주세요.", code));
            return;
        }
        store.createUnusableCode(EmailPurpose.PASSWORD_RESET, email);
        if (due) {
            mailWithdrawalDue(slot, email);
        } else if (owner.isPresent()) {
            mail(slot, email, "카카오로 로그인해 주세요",
                    "이 이메일은 카카오 로그인으로 가입돼 있어 비밀번호가 없습니다. 로그인 화면에서 카카오 로그인을 눌러 주세요.");
        }
    }

    private void mailWithdrawalDue(Mailer.Slot slot, String email) {
        mail(slot, email, "탈퇴를 처리하고 있습니다",
                "탈퇴를 취소할 수 있는 기간이 지나 계정을 정리하고 있습니다. 한 시간쯤 뒤에 같은 이메일로 다시 가입할 수 있습니다.");
    }

    private static String codeText(String lead, String code) {
        return lead + "\n\n    " + code + "\n\n코드는 " + EmailCodeStore.CODE_TTL.toMinutes()
                + "분 동안 쓸 수 있습니다. 다른 사람에게 알려 주지 마세요.";
    }

    private void mail(Mailer.Slot slot, String to, String subject, String text) {
        slot.send(new Mail(to, "[Attacca] " + subject, text
                + "\n\n직접 요청하지 않았다면 이 메일은 무시해 주세요.\n" + mailProperties.siteUrl()));
    }
}
