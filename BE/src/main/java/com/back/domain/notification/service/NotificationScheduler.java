package com.back.domain.notification.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 알림 메일을 보내고 오래된 알림을 지운다. 여러 서버가 함께 돌아도 된다. */
@Component
@RequiredArgsConstructor
class NotificationScheduler {

    private final NotificationMailer mailer;
    private final NotificationService notificationService;

    @Scheduled(cron = "${app.notification.mail-cron}", zone = "Asia/Seoul")
    void sendMails() {
        mailer.sendDue();
    }

    @Scheduled(cron = "${app.notification.cleanup-cron}", zone = "Asia/Seoul")
    void deleteOld() {
        notificationService.deleteOld();
    }
}
