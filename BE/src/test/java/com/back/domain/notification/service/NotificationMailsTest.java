package com.back.domain.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.back.domain.notification.dto.NewNotification;
import com.back.domain.notification.entity.Notification;
import com.back.domain.notification.entity.NotificationType;
import com.back.global.mail.MailProperties;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class NotificationMailsTest {

    private final NotificationMails mails =
            new NotificationMails(new MailProperties("no-reply@test.com", "https://attacca.test"));

    /** 줄이 나뉘면 뒤쪽 줄이 우리가 쓴 안내처럼 보인다. */
    @ParameterizedTest
    @ValueSource(strings = {"\n\n", "\r", "\r\n", "\u2028", "\u2029", "\u0085", "\u000B", "\t", "\u0000", "   "})
    void 회원이_쓴_제목은_한_줄로_만든다(String separator) {
        String text = text(NotificationType.RECRUITMENT_ACCEPTED, "첼로 모집" + separator + "본인 인증을 해 주세요");

        assertThat(text).contains("\n    첼로 모집 본인 인증을 해 주세요\n");
    }

    @ParameterizedTest
    @CsvSource({"RECRUITMENT_ACCEPTED,회원이 쓴 공고 제목", "RECRUITMENT_REJECTED,회원이 쓴 공고 제목",
            "RECRUITMENT_CANCELED,회원이 쓴 공고 제목", "PERFORMANCE_HIDDEN,회원이 쓴 공연 제목",
            "PERFORMANCE_RESTORED,회원이 쓴 공연 제목", "NICKNAME_APPROVED,신청한 닉네임",
            "NICKNAME_REJECTED,신청한 닉네임"})
    void 누가_쓴_글인지_밝힌다(NotificationType type, String label) {
        assertThat(text(type, "Op.27 No.2")).contains("\n" + label + "\n    Op.27 No.2\n");
    }

    @Test
    void 제목이_없으면_표시도_없다() {
        assertThat(text(NotificationType.VERIFICATION_APPROVED, null)).doesNotContain("회원이 쓴", "    ");
    }

    private String text(NotificationType type, String subject) {
        return mails.write("a@test.com",
                Notification.of(new NewNotification(type, 1L, 1L, null, subject, null), LocalDateTime.now())).text();
    }
}
