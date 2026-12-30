package com.back.domain.notification.service;

import com.back.domain.notification.dto.response.EmailSettingResponse;
import com.back.domain.notification.dto.response.NotificationResponse;
import com.back.domain.notification.entity.EmailTopic;
import com.back.domain.notification.entity.Notification;
import com.back.domain.notification.repository.EmailOptOuts;
import com.back.domain.notification.repository.NotificationRepository;
import com.back.global.common.CursorPage;
import com.back.global.common.TimeCursor;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 회원이 자기 알림을 보고 메일 수신을 정한다. */
@Service
@RequiredArgsConstructor
@Transactional
public class NotificationService {

    private static final Duration RETENTION = Duration.ofDays(90);

    private final NotificationRepository notifications;
    private final EmailOptOuts optOuts;
    private final Clock clock;

    @Transactional(readOnly = true)
    public CursorPage<NotificationResponse, TimeCursor> getMine(Long memberId, TimeCursor cursor, int size) {
        TimeCursor start = TimeCursor.orLatest(cursor);
        List<Notification> rows = notifications.findByRecipient(memberId, start.at(), start.id(), Limit.of(size + 1));
        return CursorPage.of(rows, size, n -> new TimeCursor(n.getCreatedAt(), n.getId()),
                page -> page.stream().map(NotificationResponse::from).toList());
    }

    @Transactional(readOnly = true)
    public long countUnread(Long memberId) {
        return notifications.countByRecipientIdAndReadAtIsNull(memberId);
    }

    /** 없거나 남의 알림이어도 똑같이 끝난다. 있는지 알려 주지 않는다. */
    public void read(Long memberId, Long notificationId) {
        notifications.markRead(memberId, notificationId, LocalDateTime.now(clock));
    }

    public void readUpTo(Long memberId, Long notificationId) {
        notifications.markReadUpTo(memberId, notificationId, LocalDateTime.now(clock));
    }

    @Transactional(readOnly = true)
    public List<EmailSettingResponse> getEmailSettings(Long memberId) {
        Set<EmailTopic> off = optOuts.of(memberId);
        return Arrays.stream(EmailTopic.values()).map(topic -> new EmailSettingResponse(topic, !off.contains(topic)))
                .toList();
    }

    public void setEmail(Long memberId, EmailTopic topic, boolean enabled) {
        optOuts.set(memberId, topic, !enabled);
    }

    /** 보관 기간이 지난 알림을 지운다. */
    public void deleteOld() {
        notifications.deleteCreatedBefore(LocalDateTime.now(clock).minus(RETENTION));
    }
}
