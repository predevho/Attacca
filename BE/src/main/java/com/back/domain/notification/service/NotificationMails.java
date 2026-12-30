package com.back.domain.notification.service;

import com.back.domain.notification.entity.Notification;
import com.back.global.mail.Mail;
import com.back.global.mail.MailProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 알림 메일의 문구. 사유는 적지 않고 사이트에서 보게 한다. 메일은 전달되거나 다른 사람이 볼 수 있다. */
@Component
@RequiredArgsConstructor
class NotificationMails {

    private final MailProperties properties;

    Mail write(String to, Notification notification) {
        String headline = headline(notification);
        String subject = notification.getSubject();
        String text = headline + "\n"
                + (subject == null ? "" : "\n    " + subject + "\n")
                + "\n지금 상태와 자세한 내용은 아래에서 볼 수 있습니다.\n" + properties.siteUrl() + "/notifications\n"
                + "\n이 메일을 받지 않으려면 아래에서 끌 수 있습니다.\n" + properties.siteUrl() + "/notifications/settings\n";
        return new Mail(to, "[Attacca] " + headline, text);
    }

    private static String headline(Notification notification) {
        return switch (notification.getType()) {
            case RECRUITMENT_APPLIED -> "공고에 새 지원이 왔습니다.";
            case RECRUITMENT_ACCEPTED -> "지원이 수락되었습니다.";
            case RECRUITMENT_REJECTED -> "지원이 거절되었습니다.";
            case RECRUITMENT_CANCELED -> "확정된 참여가 취소되었습니다.";
            case VERIFICATION_APPROVED -> "연주자 인증이 승인되었습니다.";
            case VERIFICATION_REJECTED -> "연주자 인증이 거절되었습니다.";
            case VERIFICATION_REVOKED -> "연주자 인증이 회수되었습니다.";
            case NICKNAME_APPROVED -> "닉네임 변경이 승인되었습니다.";
            case NICKNAME_REJECTED -> "닉네임 변경이 거절되었습니다.";
            case PERFORMANCE_HIDDEN -> "등록한 공연이 숨겨졌습니다.";
            case PERFORMANCE_RESTORED -> "숨겨졌던 공연이 다시 공개되었습니다.";
        };
    }
}
