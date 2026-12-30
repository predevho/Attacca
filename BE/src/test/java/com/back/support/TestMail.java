package com.back.support;

import com.back.domain.member.email.EmailCodeStore;
import com.back.domain.member.email.EmailPurpose;
import com.back.domain.member.entity.MemberIdentity;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.mail.Mail;
import com.back.global.mail.Mailer;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/** 메일을 밖으로 보내지 않고 모아 둔다. */
@Primary
@Component
@RequiredArgsConstructor
public class TestMail implements Mailer {

    private static final Pattern CODE = Pattern.compile("^ {4}(\\d{6})$", Pattern.MULTILINE);

    private final EmailCodeStore emailCodes;
    private volatile boolean full;
    private volatile boolean down;
    private volatile String refused;
    private final List<Mail> sent = new CopyOnWriteArrayList<>();

    @Override
    public Slot open() {
        if (full) {
            throw new BusinessException(ErrorCode.MAIL_UNAVAILABLE);
        }
        return new Slot() {
            @Override
            public void send(Mail mail) {
                sent.add(mail);
            }

            @Override
            public void close() {
            }
        };
    }

    @Override
    public boolean isReady() {
        return true;
    }

    @Override
    public Delivery deliver(Mail mail) {
        if (down) {
            return Delivery.UNAVAILABLE;
        }
        if (mail.to().equals(refused)) {
            return Delivery.REFUSED;
        }
        sent.add(mail);
        return Delivery.ACCEPTED;
    }

    /** 메일 서버가 이 주소만 거절하게 한다. null이면 모두 받는다. */
    public void setRefused(String email) {
        this.refused = email;
    }

    /** 메일 서버가 답하지 않는 상황을 만든다. */
    public void setDown(boolean down) {
        this.down = down;
    }

    /** 밀린 메일이 많아 더 맡지 못하는 상황을 만든다. */
    public void setFull(boolean full) {
        this.full = full;
    }

    public List<Mail> to(String email) {
        return sent.stream().filter(mail -> mail.to().equals(email)).toList();
    }

    /** 가장 최근 메일에 적힌 코드. */
    public String lastCode(String email) {
        Matcher matcher = CODE.matcher(to(email).getLast().text());
        if (!matcher.find()) {
            throw new AssertionError("메일에 코드가 없다");
        }
        return matcher.group(1);
    }

    /** 이메일 확인을 마친 것으로 하고 가입에 쓸 증표를 준다. */
    public String signupTicket(String email) {
        String owner = MemberIdentity.email(email);
        return emailCodes.verify(EmailPurpose.SIGNUP, owner, emailCodes.createCode(EmailPurpose.SIGNUP, owner, ""));
    }
}
