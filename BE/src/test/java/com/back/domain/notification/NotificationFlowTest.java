package com.back.domain.notification;

import static com.back.support.TestRecruitment.SEOCHO;
import static com.back.support.TestRecruitment.partRequests;
import static org.assertj.core.api.Assertions.assertThat;

import com.back.domain.member.entity.Instrument;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberEraser;
import com.back.domain.notification.dto.response.NotificationResponse;
import com.back.domain.notification.entity.EmailTopic;
import com.back.domain.notification.entity.NotificationType;
import com.back.domain.notification.service.NotificationMailer;
import com.back.domain.notification.service.NotificationService;
import com.back.domain.recruitment.dto.request.ApplyRecruitmentRequest;
import com.back.domain.recruitment.dto.request.RecruitmentPostingRequest;
import com.back.domain.recruitment.entity.PayType;
import com.back.domain.recruitment.service.RecruitmentApplicationService;
import com.back.domain.recruitment.service.RecruitmentPostingService;
import com.back.domain.verifiedperformer.dto.request.GrantRequest;
import com.back.domain.verifiedperformer.dto.request.NicknameChangeCreateRequest;
import com.back.domain.verifiedperformer.service.NicknameChangeService;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import com.back.global.mail.Mail;
import com.back.support.LockWaits;
import com.back.support.TestMail;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/** 업무 처리부터 알림과 메일까지. 실제로 커밋해서 본다. */
@SpringBootTest
@ActiveProfiles("test")
class NotificationFlowTest {

    @Autowired RecruitmentPostingService postings;
    @Autowired RecruitmentApplicationService applications;
    @Autowired VerifiedPerformerService verifications;
    @Autowired NicknameChangeService nicknames;
    @Autowired NotificationService notifications;
    @Autowired NotificationMailer mailer;
    @Autowired MemberRepository members;
    @Autowired MemberEraser eraser;
    @Autowired TestMail mail;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;

    private Member author;
    private Member applicant;
    private Long posting;

    @BeforeEach
    void setUp() {
        author = member();
        applicant = member();
        posting = postings.register(author.getId(), new RecruitmentPostingRequest("첼로 모집", null,
                partRequests(3, Instrument.CELLO), SEOCHO, null, PayType.PAID, null, null, List.of())).id();
    }

    @AfterEach
    void tearDown() {
        mail.setDown(false);
        mail.setRefused(null);
        jdbc.update("delete from notification_email");
    }

    @Test
    void 새_지원은_작성자에게_사이트_안에서만_알린다() {
        apply();

        assertThat(mine(author)).singleElement().satisfies(n -> {
            assertThat(n.type()).isEqualTo(NotificationType.RECRUITMENT_APPLIED);
            assertThat(n.targetId()).isEqualTo(posting);
            assertThat(n.subject()).isEqualTo("첼로 모집");
            assertThat(n.read()).isFalse();
        });
        mailer.sendDue();
        assertThat(mail.to(author.getEmail())).isEmpty();
    }

    @Test
    void 수락하면_지원자에게_알리고_메일은_한_번만_보낸다() {
        applications.accept(author.getId(), apply());
        assertThat(mail.to(applicant.getEmail())).as("업무를 처리하는 중에는 보내지 않는다").isEmpty();

        mailer.sendDue();
        mailer.sendDue();

        assertThat(types(applicant)).containsExactly(NotificationType.RECRUITMENT_ACCEPTED);
        assertThat(mail.to(applicant.getEmail())).singleElement().satisfies(sent -> {
            assertThat(sent.subject()).isEqualTo("[Attacca] 지원이 수락되었습니다.");
            assertThat(sent.text()).contains("첼로 모집", "/notifications");
        });
    }

    @Test
    void 처리가_취소되면_알림도_메일도_없다() {
        Long application = apply();
        tx.executeWithoutResult(status -> {
            applications.accept(author.getId(), application);
            status.setRollbackOnly();
        });
        mailer.sendDue();

        assertThat(mine(applicant)).isEmpty();
        assertThat(mail.to(applicant.getEmail())).isEmpty();
    }

    @Test
    void 공고를_지운_뒤의_취소도_작성자가_사유를_본다() {
        Long application = apply();
        applications.accept(author.getId(), application);
        postings.deletePosting(author.getId(), false, posting);

        applications.cancel(applicant.getId(), application, "다른 일정이 생겼습니다.");
        mailer.sendDue();

        assertThat(mine(author)).first().satisfies(n -> {
            assertThat(n.type()).isEqualTo(NotificationType.RECRUITMENT_CANCELED);
            assertThat(n.subject()).isEqualTo("첼로 모집");
            assertThat(n.detail()).isEqualTo("다른 일정이 생겼습니다.");
        });
        assertThat(mail.to(author.getEmail())).singleElement()
                .satisfies(sent -> assertThat(sent.text()).as("사유는 메일에 적지 않는다").doesNotContain("다른 일정"));
        assertThat(mail.to(applicant.getEmail())).as("이미 취소된 참여의 수락 메일은 보내지 않는다").isEmpty();
    }

    @Test
    void 취소된_뒤_다시_지원해_수락되면_다시_알린다() {
        Long first = apply();
        applications.accept(author.getId(), first);
        applications.cancel(author.getId(), first, "일정 변경");
        applications.accept(author.getId(), apply());

        assertThat(types(applicant)).containsExactly(NotificationType.RECRUITMENT_ACCEPTED,
                NotificationType.RECRUITMENT_CANCELED, NotificationType.RECRUITMENT_ACCEPTED);
    }

    @Test
    void 메일을_끈_회원에게는_알림만_남긴다() {
        notifications.setEmail(applicant.getId(), EmailTopic.RECRUITMENT_RESULT, false);
        applications.reject(author.getId(), apply());
        mailer.sendDue();

        assertThat(types(applicant)).containsExactly(NotificationType.RECRUITMENT_REJECTED);
        assertThat(mail.to(applicant.getEmail())).isEmpty();
    }

    @Test
    void 기다리는_사이_메일을_끄면_보내지_않고_다시_켜도_지난_것은_가지_않는다() {
        applications.reject(author.getId(), apply());
        notifications.setEmail(applicant.getId(), EmailTopic.RECRUITMENT_RESULT, false);
        mailer.sendDue();
        notifications.setEmail(applicant.getId(), EmailTopic.RECRUITMENT_RESULT, true);
        mailer.sendDue();

        assertThat(mail.to(applicant.getEmail())).isEmpty();
    }

    @Test
    void 메일_서버가_멈추면_나중에_다시_보낸다() {
        applications.reject(author.getId(), apply());
        mail.setDown(true);
        mailer.sendDue();
        mail.setDown(false);

        mailer.sendDue();
        assertThat(mail.to(applicant.getEmail())).as("다음 시도 시각 전에는 보내지 않는다").isEmpty();

        jdbc.update("update notification_email set next_attempt_at = now() - interval '1 second'");
        mailer.sendDue();
        assertThat(mail.to(applicant.getEmail())).hasSize(1);
    }

    @Test
    void 거절된_주소가_있어도_다른_메일은_같은_차례에_보낸다() {
        Member other = member();
        applications.reject(author.getId(), apply());
        Long second = applications.apply(other.getId(), posting, new ApplyRecruitmentRequest(Instrument.CELLO, "지원")).id();
        applications.reject(author.getId(), second);
        mail.setRefused(applicant.getEmail());

        mailer.sendDue();
        assertThat(mail.to(other.getEmail())).hasSize(1);
    }

    @Test
    void 승인_메일이_밀린_사이_회수되면_회수만_보낸다() {
        Long verification = verifications.grant(new GrantRequest(applicant.getId(), "확인", "공식 이메일로 확인"), 99L).id();
        verifications.revoke(verification, 99L, "본인 요청");
        mailer.sendDue();

        assertThat(mail.to(applicant.getEmail())).extracting(Mail::subject)
                .containsExactly("[Attacca] 연주자 인증이 회수되었습니다.");
    }

    @Test
    void 탈퇴를_신청한_회원에게는_메일을_보내지_않지만_알림은_남기고_확정되면_지운다() {
        Long application = apply();
        applications.accept(author.getId(), application);
        requestWithdrawal(author, LocalDateTime.now());

        applications.cancel(applicant.getId(), application, "사정이 생겼습니다.");
        mailer.sendDue();
        assertThat(types(author)).startsWith(NotificationType.RECRUITMENT_CANCELED);
        assertThat(mail.to(author.getEmail())).isEmpty();

        requestWithdrawal(author, LocalDateTime.now().minusDays(8));
        assertThat(eraser.erase(author.getId(), LocalDateTime.now().minusDays(7))).isTrue();
        assertThat(mine(author)).isEmpty();
    }

    @Test
    void 탈퇴가_확정되는_사이_취소해도_멈추지_않고_지운_알림이_되살아나지_않는다() throws Exception {
        Long application = apply();
        applications.accept(author.getId(), application);
        requestWithdrawal(author, LocalDateTime.now().minusDays(8));

        CompletableFuture<?> cancel = tx.execute(status -> {
            eraser.erase(author.getId(), LocalDateTime.now().minusDays(7));
            CompletableFuture<?> waiting = CompletableFuture.runAsync(
                    () -> applications.cancel(applicant.getId(), application, "늦은 취소"));
            awaitLock();
            return waiting;
        });
        cancel.get(10, TimeUnit.SECONDS);

        assertThat(jdbc.queryForObject("select count(*) from notification where recipient_id = ?", Integer.class,
                author.getId())).isZero();
        assertThat(jdbc.queryForObject("select status from recruitment_application where id = ?", String.class,
                application)).isEqualTo("CANCELED");
    }

    @Test
    void 인증과_닉네임_심사_결과를_사유와_함께_알린다() {
        Long verification = verifications.grant(new GrantRequest(applicant.getId(), "수상 경력 확인", "공식 이메일로 확인"), 99L).id();
        String nickname = "새이름" + System.nanoTime() % 100000;
        Long request = nicknames.request(applicant.getId(), new NicknameChangeCreateRequest(nickname)).id();
        nicknames.reject(request, 99L, "다른 연주자와 혼동됩니다.");
        mailer.sendDue();
        verifications.revoke(verification, 99L, "본인 요청");
        mailer.sendDue();

        assertThat(mine(applicant)).extracting(NotificationResponse::type, NotificationResponse::subject,
                NotificationResponse::detail).containsExactly(
                org.assertj.core.groups.Tuple.tuple(NotificationType.VERIFICATION_REVOKED, null, "본인 요청"),
                org.assertj.core.groups.Tuple.tuple(NotificationType.NICKNAME_REJECTED, nickname, "다른 연주자와 혼동됩니다."),
                org.assertj.core.groups.Tuple.tuple(NotificationType.VERIFICATION_APPROVED, null, "수상 경력 확인"));
        assertThat(mail.to(applicant.getEmail())).extracting(Mail::subject).containsExactly(
                "[Attacca] 연주자 인증이 승인되었습니다.", "[Attacca] 닉네임 변경이 거절되었습니다.",
                "[Attacca] 연주자 인증이 회수되었습니다.");
    }

    private void awaitLock() {
        try {
            LockWaits.awaitOne(jdbc);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private Long apply() {
        return applications.apply(applicant.getId(), posting,
                new ApplyRecruitmentRequest(Instrument.CELLO, "지원합니다.")).id();
    }

    private void requestWithdrawal(Member member, LocalDateTime when) {
        jdbc.update("update member set withdrawal_requested_at = ?, withdrawal_id = 'w' where id = ?", when, member.getId());
    }

    private List<NotificationResponse> mine(Member member) {
        return notifications.getMine(member.getId(), null, 20).items();
    }

    private List<NotificationType> types(Member member) {
        return mine(member).stream().map(NotificationResponse::type).toList();
    }

    private Member member() {
        String name = "n" + System.nanoTime();
        return members.save(Member.createLocal(name, "pw", name + "@attacca.com", name.substring(name.length() - 12)));
    }
}
