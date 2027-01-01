package com.back.global.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.back.global.exception.ErrorCode;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.mail.Address;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.SendFailedException;
import jakarta.mail.Session;
import jakarta.mail.internet.ContentType;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

@ExtendWith(OutputCaptureExtension.class)
class SmtpMailerTest {

    private static final Mail MAIL = new Mail("a@test.com", "제목", "내용");

    private final JavaMailSender sender = mock(JavaMailSender.class);
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    @BeforeEach
    void 빈_메일을_만들어_준다() {
        given(sender.createMimeMessage()).willAnswer(call -> new MimeMessage((Session) null));
    }

    @Test
    void 맡기면_정한_주소로_보낸다() throws Exception {
        mailer("no-reply@test.com", "smtp").open().send(MAIL);

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender, timeout(3000)).send(sent.capture());
        MimeMessage message = sent.getValue();
        assertThat(message.getFrom()).containsExactly(new InternetAddress("no-reply@test.com"));
        assertThat(message.getAllRecipients()).containsExactly(new InternetAddress("a@test.com"));
        assertThat(message.getSubject()).isEqualTo("제목");
    }

    @Test
    void 글자와_HTML을_함께_보낸다() throws Exception {
        mailer("no-reply@test.com", "smtp").deliver(MAIL);

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(sent.capture());
        MimeMessageParser parts = MimeMessageParser.parse(sent.getValue());
        assertThat(parts.types()).containsExactly("text/plain", "text/html");
        assertThat(parts.contents().get(0)).isEqualTo("내용");
        assertThat(parts.contents().get(1)).contains("<html", "내용");
    }

    @ParameterizedTest
    @CsvSource({"'',smtp", "a@test.com,''"})
    void 설정이_없으면_보내지_않고_503으로_알린다(String from, String host) {
        SmtpMailer mailer = mailer(from, host);

        assertThatThrownBy(mailer::open).extracting("errorCode").isEqualTo(ErrorCode.MAIL_UNAVAILABLE);
        verify(sender, never()).send(any(MimeMessage.class));
    }

    @Test
    void 발송에_실패하면_세고_다음_메일은_계속_보낸다() throws Exception {
        willThrow(new MailSendException("거절")).willDoNothing().given(sender).send(any(MimeMessage.class));
        SmtpMailer mailer = mailer("a@test.com", "smtp");

        assertThatCode(() -> mailer.open().send(MAIL)).doesNotThrowAnyException();
        mailer.open().send(MAIL);
        mailer.close();

        verify(sender, timeout(3000).times(2)).send(any(MimeMessage.class));
        assertThat(meters.counter("mail.failed").count()).isEqualTo(1);
    }

    @Test
    void 주소_거절과_서버_문제를_구분한다() throws Exception {
        SendFailedException refused = new SendFailedException("거절", null, new Address[0],
                new Address[0], new Address[] {new InternetAddress("a@test.com")});
        willThrow(new MailSendException(Map.of("mail", refused))).willThrow(new MailSendException("연결 실패"))
                .willDoNothing().given(sender).send(any(MimeMessage.class));
        SmtpMailer mailer = mailer("a@test.com", "smtp");

        assertThat(mailer.deliver(MAIL)).isEqualTo(Mailer.Delivery.REFUSED);
        assertThat(mailer.deliver(MAIL)).isEqualTo(Mailer.Delivery.UNAVAILABLE);
        assertThat(mailer.deliver(MAIL)).isEqualTo(Mailer.Delivery.ACCEPTED);
    }

    @Test
    void 메일_서버가_멈춰_밀리면_기다리게_하지_않고_거절한다() throws Exception {
        CountDownLatch stuck = new CountDownLatch(1);
        willAnswer(call -> {
            stuck.await();
            return null;
        }).given(sender).send(any(MimeMessage.class));
        SmtpMailer mailer = mailer("a@test.com", "smtp");
        for (int i = 0; i < 100; i++) {
            mailer.open().send(MAIL);
        }

        assertThatThrownBy(mailer::open).extracting("errorCode").isEqualTo(ErrorCode.MAIL_UNAVAILABLE);

        stuck.countDown();
        mailer.close();
    }

    @Test
    void 보내지_않고_닫으면_자리를_돌려준다() {
        SmtpMailer mailer = mailer("a@test.com", "smtp");
        for (int i = 0; i < 200; i++) {
            mailer.open().close();
        }
        assertThatCode(mailer::open).doesNotThrowAnyException();
    }

    @Test
    void 발송에_실패해도_제목과_내용을_로그에_남기지_않는다(CapturedOutput output) throws Exception {
        willThrow(new MailSendException("a@test.com 거절")).given(sender).send(any(MimeMessage.class));
        SmtpMailer mailer = mailer("a@test.com", "smtp");

        mailer.open().send(new Mail("a@test.com", "제목 123456", "내용 123456"));
        mailer.close();

        assertThat(output).contains("MailSendException").doesNotContain("123456").doesNotContain("a@test.com");
    }

    private SmtpMailer mailer(String from, String host) {
        return new SmtpMailer(sender, new MailProperties(from, "https://test"), host, meters);
    }

    /** 메일 안의 본문을 나온 순서대로 꺼낸다. */
    private record MimeMessageParser(List<String> types, List<String> contents) {

        static MimeMessageParser parse(MimeMessage message) throws Exception {
            message.saveChanges();
            MimeMessageParser parser = new MimeMessageParser(new ArrayList<>(), new ArrayList<>());
            parser.collect(message);
            return parser;
        }

        private void collect(Part part) throws Exception {
            if (part.getContent() instanceof Multipart parts) {
                for (int i = 0; i < parts.getCount(); i++) {
                    collect(parts.getBodyPart(i));
                }
                return;
            }
            types.add(new ContentType(part.getContentType()).getBaseType().toLowerCase(Locale.ROOT));
            contents.add((String) part.getContent());
        }
    }
}
