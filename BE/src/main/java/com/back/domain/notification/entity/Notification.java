package com.back.domain.notification.entity;

import com.back.domain.notification.dto.NewNotification;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 회원에게 알린 일. 읽은 시각 말고는 바뀌지 않는다. */
@Entity
@Table(name = "notification")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long recipientId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private NotificationType type;

    @Column(nullable = false)
    private Long sourceId;

    private Long targetId;

    @Column(length = 100)
    private String subject;

    @Column(length = 500)
    private String detail;

    private LocalDateTime readAt;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public static Notification of(NewNotification fact, LocalDateTime now) {
        Notification notification = new Notification();
        notification.recipientId = fact.recipientId();
        notification.type = fact.type();
        notification.sourceId = fact.sourceId();
        notification.targetId = fact.targetId();
        notification.subject = fact.subject();
        notification.detail = fact.detail();
        notification.createdAt = now;
        return notification;
    }
}
