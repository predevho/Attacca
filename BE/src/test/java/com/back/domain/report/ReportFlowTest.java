package com.back.domain.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberEraser;
import com.back.domain.notification.dto.response.NotificationResponse;
import com.back.domain.notification.entity.NotificationType;
import com.back.domain.notification.service.NotificationMailer;
import com.back.domain.notification.service.NotificationService;
import com.back.domain.performance.dto.request.PerformanceRequest;
import com.back.domain.performance.service.PerformanceService;
import com.back.domain.report.dto.request.DecisionRequest;
import com.back.domain.report.dto.request.ReportRequest;
import com.back.domain.report.dto.response.ReportCaseResponse;
import com.back.domain.report.dto.response.ReportCaseState;
import com.back.domain.report.dto.response.ReportCaseSummary;
import com.back.domain.report.entity.DecisionAction;
import com.back.domain.report.entity.ReportReason;
import com.back.domain.report.entity.ReportTargetType;
import com.back.domain.report.service.ReportDecisionService;
import com.back.domain.report.service.ReportService;
import com.back.global.common.CursorPage;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.mail.Mail;
import com.back.support.LockWaits;
import com.back.support.TestMail;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/** 신고부터 처리와 알림까지. 실제로 커밋해서 본다. */
@SpringBootTest
@ActiveProfiles("test")
class ReportFlowTest {

    private static final ReportTargetType TYPE = ReportTargetType.PERFORMANCE;

    @Autowired PerformanceService performances;
    @Autowired ReportService reports;
    @Autowired ReportDecisionService decisions;
    @Autowired NotificationService notifications;
    @Autowired NotificationMailer mailer;
    @Autowired MemberRepository members;
    @Autowired MemberEraser eraser;
    @Autowired TestMail mail;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;

    private Member organizer;
    private Member reporter;
    private Long admin;
    private Long id;

    @BeforeEach
    void setUp() {
        clear();
        organizer = member();
        reporter = member();
        admin = member().getId();
        id = register("가짜 음악회");
    }

    @AfterEach
    void clear() {
        jdbc.update("delete from report");
        jdbc.update("delete from report_decision");
        jdbc.update("delete from notification_email");
    }

    @Test
    void 없거나_숨긴_것과_내_것은_신고할_수_없고_한_번만_신고한다() {
        report(reporter);

        assertError(() -> report(reporter), ErrorCode.ALREADY_REPORTED);
        assertError(() -> report(organizer), ErrorCode.REPORT_OWN_CONTENT);
        decide(DecisionAction.HIDE);
        assertError(() -> report(member()), ErrorCode.REPORT_TARGET_NOT_FOUND);
        decide(DecisionAction.RESTORE);
        assertError(() -> report(reporter), ErrorCode.ALREADY_REPORTED);
        performances.deletePerformance(organizer.getId(), false, id);
        assertError(() -> report(member()), ErrorCode.REPORT_TARGET_NOT_FOUND);
    }

    @Test
    void 숨겼다_되돌렸다_다시_숨겨도_그때마다_주최자에게_알린다() {
        report(reporter);
        decide(DecisionAction.HIDE);
        assertError(() -> performances.getPublicPerformance(id), ErrorCode.PERFORMANCE_NOT_FOUND);
        decide(DecisionAction.RESTORE);
        assertThat(performances.getPublicPerformance(id).title()).isEqualTo("가짜 음악회");
        report(member());
        decide(DecisionAction.HIDE);
        mailer.sendDue();

        assertThat(mine()).extracting(NotificationResponse::type).containsExactly(NotificationType.PERFORMANCE_HIDDEN,
                NotificationType.PERFORMANCE_RESTORED, NotificationType.PERFORMANCE_HIDDEN);
        assertThat(mine().getFirst().targetId()).isEqualTo(id);
        assertThat(mine().getFirst().detail()).isEqualTo("HIDE 사유");
        assertThat(mail.to(organizer.getEmail())).as("뒤집힌 처리의 메일은 보내지 않는다").extracting(Mail::subject)
                .containsExactly("[Attacca] 등록한 공연이 숨겨졌습니다.");
        assertThat(decisions.getCase(admin, TYPE, id).decisions()).hasSize(3);
    }

    @Test
    void 문제없음은_신고만_닫고_주최자에게_알리지_않는다() {
        report(reporter);
        decide(DecisionAction.DISMISS);

        assertThat(performances.getPublicPerformance(id).id()).isEqualTo(id);
        assertThat(mine()).isEmpty();
        assertThat(decisions.getOpenCases(null, 20).items()).isEmpty();
        assertError(() -> decide(DecisionAction.DISMISS), ErrorCode.REPORT_CASE_CHANGED);
    }

    @Test
    void 보는_사이_내용이_바뀌거나_다른_관리자가_처리했으면_옛_판단을_실행하지_않는다() {
        report(reporter);
        ReportCaseResponse seen = decisions.getCase(admin, TYPE, id);
        performances.editPerformance(organizer.getId(), id, request("고친 음악회"));
        assertError(() -> decide(DecisionAction.HIDE, seen), ErrorCode.REPORT_CASE_CHANGED);
        ReportCaseResponse again = decisions.getCase(admin, TYPE, id);
        assertThat(again.reports().getFirst().changedSince()).isTrue();

        report(member());
        decide(DecisionAction.DISMISS, again);
        report(member());
        assertError(() -> decide(DecisionAction.HIDE, again), ErrorCode.REPORT_CASE_CHANGED);
        assertThat(performances.getPublicPerformance(id).title()).isEqualTo("고친 음악회");
        assertThat(decisions.getCase(admin, TYPE, id).decisions()).as("거절된 처리는 기록에 남지 않는다").hasSize(1);
    }

    @Test
    void 본_뒤에_온_신고는_남고_숨긴_뒤에도_마저_처리한다() {
        report(reporter);
        ReportCaseResponse seen = decisions.getCase(admin, TYPE, id);
        report(member());
        decide(DecisionAction.HIDE, seen);

        ReportCaseResponse left = decisions.getCase(admin, TYPE, id);
        assertThat(left.openCount()).isEqualTo(1);
        assertThat(left.state()).isEqualTo(ReportCaseState.HIDDEN);
        assertError(() -> decide(DecisionAction.HIDE), ErrorCode.REPORT_CASE_CHANGED);
        decide(DecisionAction.DISMISS);
        assertThat(decisions.getOpenCases(null, 20).items()).isEmpty();
        assertThat(decisions.getHiddenCases(null, 20).items()).extracting(ReportCaseSummary::targetId).containsExactly(id);
        decide(DecisionAction.RESTORE);
        assertThat(decisions.getHiddenCases(null, 20).items()).isEmpty();
    }

    @Test
    void 처리하기_전에_지운_공연은_숨길_수_없고_신고만_닫는다() {
        report(reporter);
        performances.deletePerformance(organizer.getId(), false, id);

        assertThat(decisions.getOpenCases(null, 20).items().getFirst().state()).isEqualTo(ReportCaseState.DELETED);
        assertError(() -> decide(DecisionAction.HIDE), ErrorCode.REPORT_CASE_CHANGED);
        decide(DecisionAction.DISMISS);
        assertThat(decisions.countOpenCases()).isZero();
    }

    @Test
    void 관리자도_자기_공연의_신고는_보거나_처리할_수_없다() {
        report(reporter);
        ReportCaseResponse seen = decisions.getCase(admin, TYPE, id);
        admin = organizer.getId();

        assertError(() -> decisions.getCase(organizer.getId(), TYPE, id), ErrorCode.REPORT_OWN_CASE);
        assertError(() -> decide(DecisionAction.DISMISS, seen), ErrorCode.REPORT_OWN_CASE);
        assertThat(decisions.countOpenCases()).isEqualTo(1);
    }

    @Test
    void 숨긴_뒤_주최자가_지우면_숨긴_것_목록에서_빠진다() {
        report(reporter);
        decide(DecisionAction.HIDE);
        performances.deletePerformance(organizer.getId(), false, id);

        assertThat(decisions.getHiddenCases(null, 20).items()).isEmpty();
    }

    @Test
    void 화면에_나오지_않은_신고까지는_닫지_않는다() {
        jdbc.update("""
                insert into report (reporter_id, target_type, target_id, reason, content_version, created_at)
                select -n, 'PERFORMANCE', ?, 'FAKE', 0, now() from generate_series(1, 101) n""", id);
        Long last = jdbc.queryForObject("select max(id) from report", Long.class);

        assertError(() -> decisions.decide(admin, TYPE, id, new DecisionRequest(DecisionAction.DISMISS, "사유", 0, null,
                last)), ErrorCode.REPORT_CASE_CHANGED);
        decisions.decide(admin, TYPE, id, new DecisionRequest(DecisionAction.DISMISS, "사유", 0, null, last - 1));
        assertThat(jdbc.queryForObject("select count(*) from report where decision_id is null", Long.class)).isEqualTo(1);
    }

    @Test
    void 처리할_목록은_먼저_신고된_것부터_빠짐없이_이어_읽는다() {
        List<Long> targets = new ArrayList<>(List.of(id));
        for (int i = 0; i < 4; i++) {
            targets.add(register("음악회 " + i));
        }
        targets.forEach(target -> report(reporter, target));
        report(member(), targets.getFirst());

        List<Long> read = new ArrayList<>();
        Long cursor = null;
        do {
            CursorPage<ReportCaseSummary, Long> page = decisions.getOpenCases(cursor, 2);
            page.items().forEach(item -> read.add(item.targetId()));
            cursor = page.nextCursor();
        } while (cursor != null);
        assertThat(read).isEqualTo(targets);
        assertThat(decisions.getOpenCases(null, 20).items().getFirst().openCount()).isEqualTo(2);
        assertThat(decisions.countOpenCases()).isEqualTo(5);
    }

    @Test
    void 동시에_처리하면_하나만_된다() throws Exception {
        report(reporter);
        ReportCaseResponse seen = decisions.getCase(admin, TYPE, id);

        CompletableFuture<?> second = tx.execute(status -> {
            decide(DecisionAction.DISMISS, seen);
            return waiting(() -> decide(DecisionAction.HIDE, seen));
        });

        assertThatThrownBy(() -> second.get(10, TimeUnit.SECONDS)).rootCause()
                .extracting("errorCode").isEqualTo(ErrorCode.REPORT_CASE_CHANGED);
        assertThat(performances.getPublicPerformance(id).id()).isEqualTo(id);
    }

    @Test
    void 숨기는_사이_주최자가_고쳐도_숨김이_풀리지_않는다() throws Exception {
        report(reporter);
        ReportCaseResponse seen = decisions.getCase(admin, TYPE, id);

        CompletableFuture<?> edit = tx.execute(status -> {
            decide(DecisionAction.HIDE, seen);
            return waiting(() -> performances.editPerformance(organizer.getId(), id, request("고침")));
        });
        edit.get(10, TimeUnit.SECONDS);

        assertThat(performances.getPerformance(organizer.getId(), false, id).hiding()).isNotNull();
    }

    @Test
    void 탈퇴가_확정되면_신고의_설명만_지우고_그_사이_온_신고는_받지_않는다() throws Exception {
        report(reporter);
        withdrawLongAgo(reporter);
        Long other = register("다른 음악회");

        CompletableFuture<?> late = tx.execute(status -> {
            eraser.erase(reporter.getId(), LocalDateTime.now().minusDays(7));
            return waiting(() -> report(reporter, other));
        });

        assertThatThrownBy(() -> late.get(10, TimeUnit.SECONDS)).rootCause()
                .extracting("errorCode").isEqualTo(ErrorCode.MEMBER_NOT_FOUND);
        assertThat(decisions.getCase(admin, TYPE, id).reports()).singleElement().satisfies(item -> {
            assertThat(item.description()).isNull();
            assertThat(item.reason()).isEqualTo(ReportReason.FAKE);
        });
    }

    @Test
    void 탈퇴한_주최자의_공연도_숨길_수_있다() {
        report(reporter);
        withdrawLongAgo(organizer);
        eraser.erase(organizer.getId(), LocalDateTime.now().minusDays(7));

        decide(DecisionAction.HIDE);
        assertError(() -> performances.getPublicPerformance(id), ErrorCode.PERFORMANCE_NOT_FOUND);
        assertThat(mine()).isEmpty();
    }

    private void withdrawLongAgo(Member member) {
        jdbc.update("update member set withdrawal_requested_at = ?, withdrawal_id = 'w' where id = ?",
                LocalDateTime.now().minusDays(8), member.getId());
    }

    /** 다른 트랜잭션에서 시작해 잠금을 기다리게 한다. */
    private CompletableFuture<?> waiting(Runnable work) {
        CompletableFuture<?> started = CompletableFuture.runAsync(work);
        try {
            LockWaits.awaitOne(jdbc);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        return started;
    }

    private void decide(DecisionAction action) {
        decide(action, decisions.getCase(admin, TYPE, id));
    }

    private void decide(DecisionAction action, ReportCaseResponse seen) {
        decisions.decide(admin, TYPE, id, new DecisionRequest(action, action + " 사유", seen.contentVersion(),
                seen.decisions().isEmpty() ? null : seen.decisions().getFirst().id(),
                seen.reports().isEmpty() ? null : seen.reports().getLast().id()));
    }

    private void report(Member member) {
        report(member, id);
    }

    private void report(Member member, Long target) {
        reports.report(member.getId(), new ReportRequest(TYPE, target, ReportReason.FAKE, "열리지 않는 공연입니다."));
    }

    private Long register(String title) {
        return performances.register(organizer.getId(), request(title)).id();
    }

    private static PerformanceRequest request(String title) {
        return new PerformanceRequest(title, null, LocalDateTime.now().plusDays(3), "예술의전당", null, null, null);
    }

    private List<NotificationResponse> mine() {
        return notifications.getMine(organizer.getId(), null, 20).items();
    }

    private void assertError(ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call).isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(expected);
    }

    private Member member() {
        String name = "r" + System.nanoTime();
        return members.save(Member.createLocal(name, "pw", name + "@attacca.com", name.substring(name.length() - 12)));
    }
}
