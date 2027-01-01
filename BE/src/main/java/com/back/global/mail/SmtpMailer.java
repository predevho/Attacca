package com.back.global.mail;

import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.MimeMessage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * SMTP로 보낸다. 요청을 기다리게 하지 않고, 답하는 시간으로 가입한 이메일인지 드러나지 않게 따로 보낸다.
 *
 * <p>{@link #open()}으로 맡긴 메일은 서버가 꺼지거나 발송에 실패하면 사라진다. 받는 사람이 다시 요청할 수 있는 메일에만 쓴다.
 */
@Slf4j
@Component
public class SmtpMailer implements Mailer {

    private static final int THREADS = 2;
    /** 보내는 중이거나 기다리는 메일을 합한 수. */
    private static final int MAX_PENDING = 100;

    private final JavaMailSender sender;
    private final MailProperties properties;
    private final boolean ready;
    private final Counter failed;
    private final Semaphore slots = new Semaphore(MAX_PENDING);
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(THREADS, THREADS, 0, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(), Thread.ofPlatform().name("mail-", 0).factory());

    public SmtpMailer(JavaMailSender sender, MailProperties properties,
            @Value("${spring.mail.host}") String host, MeterRegistry meters) {
        this.sender = sender;
        this.properties = properties;
        this.ready = !host.isBlank() && !properties.from().isBlank();
        this.failed = Counter.builder("mail.failed").description("보내지 못한 메일").register(meters);
        if (!ready) {
            log.warn("MAIL_HOST나 MAIL_FROM이 없어 메일을 보내지 않습니다. 가입과 비밀번호 재설정을 쓸 수 없습니다.");
        }
    }

    @Override
    public boolean isReady() {
        return ready;
    }

    @Override
    public Slot open() {
        if (!ready) {
            throw new BusinessException(ErrorCode.MAIL_UNAVAILABLE);
        }
        if (!slots.tryAcquire()) {
            log.error("밀린 메일이 많아 더 맡지 못합니다.");
            throw new BusinessException(ErrorCode.MAIL_UNAVAILABLE);
        }
        return new SmtpSlot();
    }

    /** 자리는 메일을 다 보냈거나, 보내지 않고 닫았을 때 한 번만 돌려준다. */
    private final class SmtpSlot implements Slot {

        private boolean used;

        @Override
        public void send(Mail mail) {
            if (used) {
                throw new IllegalStateException("자리 하나로 한 통만 보낼 수 있다");
            }
            executor.execute(() -> {
                try {
                    deliver(mail);
                } finally {
                    slots.release();
                }
            });
            used = true;
        }

        @Override
        public void close() {
            if (!used) {
                used = true;
                slots.release();
            }
        }
    }

    @Override
    public Delivery deliver(Mail mail) {
        try {
            sender.send(compose(mail));
            return Delivery.ACCEPTED;
        } catch (MailException e) {
            failed.increment();
            // 제목과 내용에는 코드가, 예외 메시지에는 주소가 들어 있을 수 있어 예외 종류만 남긴다.
            log.error("메일을 보내지 못했습니다. 원인={}", e.getClass().getSimpleName());
            return isAddressRefused(e) ? Delivery.REFUSED : Delivery.UNAVAILABLE;
        }
    }

    /** HTML을 보여 주지 못하는 메일 앱을 위해 글자 본문도 함께 넣는다. */
    private MimeMessage compose(Mail mail) {
        MimeMessage message = sender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(properties.from());
            helper.setTo(mail.to());
            helper.setSubject(mail.subject());
            helper.setText(mail.text(), MailHtml.render(mail, properties.siteUrl()));
            return message;
        } catch (MessagingException e) {
            throw new MailPreparationException(e);
        }
    }

    private static boolean isAddressRefused(MailException e) {
        return e instanceof MailSendException failure && failure.getFailedMessages().values().stream()
                .anyMatch(cause -> cause instanceof SendFailedException refused
                        && refused.getInvalidAddresses() != null && refused.getInvalidAddresses().length > 0);
    }

    /** 맡은 메일은 되도록 보내고 끝낸다. */
    @PreDestroy
    void close() throws InterruptedException {
        executor.shutdown();
        if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
            executor.shutdownNow();
        }
    }
}
