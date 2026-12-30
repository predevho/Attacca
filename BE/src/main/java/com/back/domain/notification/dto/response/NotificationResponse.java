package com.back.domain.notification.dto.response;

import com.back.domain.notification.entity.Notification;
import com.back.domain.notification.entity.NotificationType;
import java.time.LocalDateTime;

/**
 * 알림 한 건. 문구와 열 화면은 클라이언트가 {@code type}과 {@code targetId}로 정한다. 웹과 앱의 주소가 다르기 때문이다.
 */
public record NotificationResponse(Long id, NotificationType type, Long targetId, String subject, String detail,
        boolean read, LocalDateTime createdAt) {

    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.getId(), n.getType(), n.getTargetId(), n.getSubject(), n.getDetail(),
                n.getReadAt() != null, n.getCreatedAt());
    }
}
