package com.back.domain.notification.service;

import com.back.domain.member.dto.MemberStanding;
import com.back.domain.member.service.MemberContacts;
import com.back.domain.notification.dto.NewNotification;
import com.back.domain.notification.entity.Notification;
import com.back.domain.notification.repository.EmailOptOuts;
import com.back.domain.notification.repository.NotificationEmailQueue;
import com.back.domain.notification.repository.NotificationRepository;
import com.back.global.mail.Mailer;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 다른 도메인이 알릴 일을 남긴다. 그 일과 같은 트랜잭션에서 저장하므로, 일이 취소되면 알림도 없고 일이 끝났으면
 * 알림도 반드시 있다. 메일은 나중에 {@link NotificationMailer}가 보낸다.
 *
 * <p>받는 회원의 행을 먼저 잠그고 불러야 한다. 그러지 않으면 탈퇴가 지운 알림이 다시 생길 수 있다.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class NotificationRecorder {

    private final NotificationRepository notifications;
    private final NotificationEmailQueue emails;
    private final EmailOptOuts optOuts;
    private final MemberContacts contacts;
    private final Mailer mailer;
    private final Clock clock;

    public void record(NewNotification fact) {
        MemberStanding standing = contacts.standingOf(fact.recipientId());
        if (standing == MemberStanding.LEFT) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        Notification saved = notifications.save(Notification.of(fact, now));
        // 탈퇴를 신청한 회원에게도 알림은 남긴다. 탈퇴를 취소하면 그동안의 일을 볼 수 있어야 한다.
        boolean wantsMail = standing == MemberStanding.ACTIVE && fact.type().emailTopic()
                .filter(topic -> !optOuts.of(fact.recipientId()).contains(topic)).isPresent();
        // 메일을 쓰지 않는 서버에서 쌓아 두면, 나중에 켰을 때 지난 메일이 나간다.
        if (wantsMail && mailer.isReady()) {
            emails.add(saved.getId(), now);
        }
    }

    /** 탈퇴가 확정된 회원의 알림과 설정을 지운다. 보낼 메일도 함께 지워진다. */
    public void eraseFor(Long memberId) {
        notifications.deleteByRecipient(memberId);
        optOuts.deleteFor(memberId);
    }
}
