package com.back.global.storage.cleanup;

import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 만료된 임시 첨부와 지우기로 표시한 파일을 주기적으로 정리한다. */
@Component
@RequiredArgsConstructor
@Slf4j
public class TemporaryAttachmentCleanupScheduler {

    private final TemporaryAttachmentCleaner cleaner;
    private final TemporaryAttachmentCleanupProperties properties;
    private final Clock clock;

    @Scheduled(cron = "${storage.temporary-cleanup.cron}",
            zone = "${storage.temporary-cleanup.zone}")
    public void cleanExpiredTemporaryFiles() {
        LocalDateTime now = LocalDateTime.now(clock);
        int deletedCount = cleaner.deleteExpired(now.minus(properties.retention()),
                now.minus(TemporaryAttachmentCleaner.UPLOAD_SETTLED));
        if (deletedCount > 0) {
            log.info("파일을 정리했습니다. count={}", deletedCount);
        }
    }
}
