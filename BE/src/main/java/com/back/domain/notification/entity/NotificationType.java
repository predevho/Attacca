package com.back.domain.notification.entity;

import java.util.Optional;

/** 알림의 종류. 메일 묶음이 있는 것만 메일로도 보낸다. */
public enum NotificationType {
    /** 새 지원. 인기 있는 공고에서 메일이 쏟아지지 않도록 사이트 안에서만 알린다. */
    RECRUITMENT_APPLIED(null),
    RECRUITMENT_ACCEPTED(EmailTopic.RECRUITMENT_RESULT),
    RECRUITMENT_REJECTED(EmailTopic.RECRUITMENT_RESULT),
    RECRUITMENT_CANCELED(EmailTopic.RECRUITMENT_CANCELLATION),
    VERIFICATION_APPROVED(EmailTopic.VERIFICATION),
    VERIFICATION_REJECTED(EmailTopic.VERIFICATION),
    VERIFICATION_REVOKED(EmailTopic.VERIFICATION),
    NICKNAME_APPROVED(EmailTopic.NICKNAME),
    NICKNAME_REJECTED(EmailTopic.NICKNAME),
    PERFORMANCE_HIDDEN(EmailTopic.MODERATION),
    PERFORMANCE_RESTORED(EmailTopic.MODERATION);

    private final EmailTopic emailTopic;

    NotificationType(EmailTopic emailTopic) {
        this.emailTopic = emailTopic;
    }

    public Optional<EmailTopic> emailTopic() {
        return Optional.ofNullable(emailTopic);
    }
}
