package com.back.domain.notification.service;

import com.back.domain.member.service.MemberContacts;
import com.back.domain.notification.entity.Notification;
import com.back.domain.notification.entity.NotificationType;
import com.back.domain.notification.repository.EmailOptOuts;
import com.back.domain.notification.repository.NotificationEmailQueue;
import com.back.domain.notification.repository.NotificationEmailQueue.Claim;
import com.back.domain.notification.repository.NotificationRepository;
import com.back.global.mail.Mail;
import com.back.global.mail.Mailer;
import com.back.global.mail.Mailer.Delivery;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 줄에 선 알림 메일을 한 통씩 보낸다. 메일 서버와 이야기하는 동안에는 트랜잭션을 열지 않는다.
 *
 * <p>메일 서버가 받은 직후 이 서버가 꺼지면 같은 메일이 한 번 더 갈 수 있다. 못 받는 것보다 두 번 받는 편이 낫다.
 */
@Slf4j
@Component
public class NotificationMailer {

    /** 한 번에 보내는 최대 수. 나머지는 다음 차례에 보낸다. */
    private static final int BATCH = 50;
    private static final List<Duration> RETRY_AFTER = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5),
            Duration.ofMinutes(30), Duration.ofHours(2));

    private final NotificationEmailQueue queue;
    private final NotificationRepository notifications;
    private final EmailOptOuts optOuts;
    private final MemberContacts contacts;
    private final NotificationMails mails;
    private final Mailer mailer;
    private final Clock clock;
    private final Counter failed;

    public NotificationMailer(NotificationEmailQueue queue, NotificationRepository notifications, EmailOptOuts optOuts,
            MemberContacts contacts, NotificationMails mails, Mailer mailer, Clock clock, MeterRegistry meters) {
        this.queue = queue;
        this.notifications = notifications;
        this.optOuts = optOuts;
        this.contacts = contacts;
        this.mails = mails;
        this.mailer = mailer;
        this.clock = clock;
        this.failed = Counter.builder("notification.mail.failed").description("끝내 보내지 못한 알림 메일").register(meters);
    }

    /** 보낼 때가 된 메일을 보낸다. 메일 서버에 문제가 있으면 이번 차례는 그만두고, 주소 하나가 거절된 것이면 계속한다. */
    public void sendDue() {
        failed.increment(queue.closeStale(LocalDateTime.now(clock)));
        if (!mailer.isReady()) {
            return;
        }
        for (int i = 0; i < BATCH; i++) {
            Optional<Claim> claim = queue.claim(LocalDateTime.now(clock));
            if (claim.isEmpty() || !send(claim.get())) {
                return;
            }
        }
    }

    /** 다음 메일을 이어서 보내도 되면 true. */
    private boolean send(Claim claim) {
        Optional<Mail> mail = notifications.findById(claim.notificationId()).flatMap(this::write);
        if (mail.isEmpty()) {
            queue.skip(claim);
            return true;
        }
        Delivery result = mailer.deliver(mail.get());
        if (result == Delivery.ACCEPTED) {
            queue.sent(claim);
            return true;
        }
        if (claim.attempt() < NotificationEmailQueue.MAX_ATTEMPTS) {
            queue.retryAt(claim, LocalDateTime.now(clock).plus(RETRY_AFTER.get(claim.attempt() - 1)));
        } else if (queue.fail(claim)) {
            failed.increment();
            log.error("알림 메일을 끝내 보내지 못했습니다. notificationId={}", claim.notificationId());
        }
        return result == Delivery.REFUSED;
    }

    /** 줄을 서 있는 동안 받는 사람의 상태나 설정이 바뀌었을 수 있어 보내기 직전에 다시 본다. */
    private Optional<Mail> write(Notification notification) {
        Long recipient = notification.getRecipientId();
        boolean optedOut = notification.getType().emailTopic().filter(optOuts.of(recipient)::contains).isPresent();
        if (optedOut || isOutdated(notification)) {
            return Optional.empty();
        }
        return contacts.findEmail(recipient).map(email -> mails.write(email, notification));
    }

    /** 늦게 나가는 수락·승인 메일이 이미 취소되거나 회수된 일을 지금도 그런 것처럼 알리지 않게 한다. */
    private boolean isOutdated(Notification notification) {
        return switch (notification.getType()) {
            case RECRUITMENT_ACCEPTED -> isUndoneBy(NotificationType.RECRUITMENT_CANCELED, notification);
            case VERIFICATION_APPROVED -> isUndoneBy(NotificationType.VERIFICATION_REVOKED, notification);
            // 숨김과 되돌림은 처리마다 source가 다르다. 같은 공연의 뒤에 온 반대 처리를 찾는다.
            case PERFORMANCE_HIDDEN -> isFollowedBy(NotificationType.PERFORMANCE_RESTORED, notification);
            case PERFORMANCE_RESTORED -> isFollowedBy(NotificationType.PERFORMANCE_HIDDEN, notification);
            default -> false;
        };
    }

    private boolean isUndoneBy(NotificationType type, Notification notification) {
        return notifications.existsByTypeAndSourceId(type, notification.getSourceId());
    }

    private boolean isFollowedBy(NotificationType type, Notification notification) {
        return notifications.existsByTypeAndTargetIdAndIdGreaterThan(type, notification.getTargetId(), notification.getId());
    }
}
