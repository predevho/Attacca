package com.back.domain.recruitment.service;

import com.back.domain.recruitment.entity.PayType;
import static com.back.support.TestRecruitment.SEOCHO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;

import com.back.domain.member.entity.Instrument;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.recruitment.dto.request.ApplyRecruitmentRequest;
import com.back.domain.recruitment.dto.request.RecruitmentPartRequest;
import com.back.domain.recruitment.dto.request.RecruitmentPostingRequest;
import com.back.domain.recruitment.dto.response.RecruitmentApplicationResponse;
import com.back.domain.recruitment.dto.response.RecruitmentPartResponse;
import com.back.domain.recruitment.entity.CancelParty;
import com.back.domain.recruitment.entity.RecruitmentApplicationStatus;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.support.LockWaits;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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

/** 악기별 모집 인원과 취소. 겹치는 요청은 앞 요청을 커밋 직전에 세우고 뒤 요청이 기다리는지 본다. */
@SpringBootTest
@ActiveProfiles("test")
class RecruitmentPartConcurrencyTest {

    private static final long TIMEOUT_SECONDS = 10;

    @Autowired RecruitmentPostingService postings;
    @Autowired RecruitmentApplicationService applications;
    @Autowired MemberRepository memberRepository;
    @Autowired TransactionTemplate transaction;
    @Autowired JdbcTemplate jdbc;

    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private Long author;
    private Long posting;

    @BeforeEach
    void setUp() {
        author = saveMember();
        posting = postings.register(author, request(part(Instrument.CELLO, 1), part(Instrument.VIOLA, null))).id();
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    @Test
    void 악기별로_확정과_지원을_세고_확정이_차면_그_악기만_막는다() {
        Long first = apply(Instrument.CELLO);
        apply(Instrument.CELLO);
        apply(Instrument.VIOLA);
        assertThat(part(Instrument.CELLO)).isEqualTo(new RecruitmentPartResponse(Instrument.CELLO, 1, 0, 2, false));

        applications.accept(author, first);

        assertThat(part(Instrument.CELLO)).isEqualTo(new RecruitmentPartResponse(Instrument.CELLO, 1, 1, 2, true));
        assertThat(errorOf(() -> apply(Instrument.CELLO))).isEqualTo(ErrorCode.RECRUITMENT_PART_FULL);
        apply(Instrument.VIOLA);
        assertThat(postings.getPosting(posting).full()).as("미정인 악기가 있으면 모집 완료가 아니다").isFalse();
        assertThat(errorOf(() -> apply(Instrument.HARP))).isEqualTo(ErrorCode.RECRUITMENT_PART_NOT_FOUND);
    }

    @Test
    void 마지막_자리를_동시에_수락해도_한_명만_확정된다() throws Exception {
        Long one = apply(Instrument.CELLO);
        Long two = apply(Instrument.CELLO);

        Future<?> second = secondWhileFirstIsOpen(
                () -> applications.accept(author, one), () -> applications.accept(author, two));

        assertThat(errorOf(second)).isEqualTo(ErrorCode.RECRUITMENT_PART_FULL);
        assertThat(part(Instrument.CELLO).accepted()).isEqualTo(1);
    }

    @Test
    void 수락되는_동안_온_지원은_자리가_찬_것을_안다() throws Exception {
        Long one = apply(Instrument.CELLO);

        Future<?> second = secondWhileFirstIsOpen(
                () -> applications.accept(author, one), () -> apply(Instrument.CELLO));

        assertThat(errorOf(second)).isEqualTo(ErrorCode.RECRUITMENT_PART_FULL);
    }

    @Test
    void 지원이_들어오는_악기를_동시에_뺄_수_없다() throws Exception {
        Future<?> edit = secondWhileFirstIsOpen(() -> apply(Instrument.VIOLA),
                () -> postings.editPosting(author, posting, request(part(Instrument.CELLO, 1))));

        assertThat(errorOf(edit)).isEqualTo(ErrorCode.RECRUITMENT_PART_IN_USE);
    }

    @Test
    void 수락되는_동안_모집_인원을_확정보다_줄일_수_없다() throws Exception {
        edit(part(Instrument.CELLO, 2));
        applications.accept(author, apply(Instrument.CELLO));
        Long two = apply(Instrument.CELLO);

        Future<?> edit = secondWhileFirstIsOpen(() -> applications.accept(author, two),
                () -> postings.editPosting(author, posting, request(part(Instrument.CELLO, 1))));

        assertThat(errorOf(edit)).isEqualTo(ErrorCode.RECRUITMENT_HEADCOUNT_TOO_SMALL);
    }

    @Test
    void 철회와_수락이_겹치면_먼저_끝난_것만_남는다() throws Exception {
        Long applicant = saveMember();
        Long application = applyAs(applicant, Instrument.CELLO);

        Future<?> accept = secondWhileFirstIsOpen(() -> applications.withdraw(applicant, application),
                () -> applications.accept(author, application));

        assertThat(errorOf(accept)).isEqualTo(ErrorCode.RECRUITMENT_INVALID_APPLICATION_STATE);
        assertThat(part(Instrument.CELLO).accepted()).isZero();
    }

    @Test
    void 탈퇴를_신청한_지원자는_수락할_수_없지만_거절할_수는_있다() {
        Long applicant = saveMember();
        Long application = applyAs(applicant, Instrument.CELLO);
        jdbc.update("update member set withdrawal_requested_at = now(), withdrawal_id = 'w' where id = ?", applicant);

        assertThat(errorOf(() -> applications.accept(author, application)))
                .isEqualTo(ErrorCode.RECRUITMENT_APPLICANT_INACTIVE);
        assertThat(errorOf(() -> applications.accept(saveMember(), application)))
                .as("남에게는 회원의 상태를 알리지 않는다").isEqualTo(ErrorCode.FORBIDDEN);
        assertThat(applications.reject(author, application).status()).isEqualTo(RecruitmentApplicationStatus.REJECTED);
    }

    @Test
    void 작성자가_탈퇴를_신청하는_동안_온_지원은_받지_않는다() throws Exception {
        Future<?> apply = secondWhileFirstIsOpen(
                () -> jdbc.update("update member set withdrawal_requested_at = now(), withdrawal_id = 'w' where id = ?",
                        author),
                () -> apply(Instrument.CELLO));

        assertThat(errorOf(apply)).isEqualTo(ErrorCode.RECRUITMENT_NOT_FOUND);
    }

    @Test
    void 수락이_기다리는_사이_작성자가_탈퇴를_신청하면_처리하지_않는다() throws Exception {
        Long accepted = apply(Instrument.CELLO);
        Long rejected = apply(Instrument.VIOLA);
        for (Callable<?> request : List.<Callable<?>>of(() -> applications.accept(author, accepted),
                () -> applications.reject(author, rejected))) {
            Future<?> late = secondWhileFirstIsOpen(() -> jdbc.update(
                    "update member set withdrawal_requested_at = now(), withdrawal_id = 'w' where id = ?", author),
                    request);
            assertThat(errorOf(late)).isEqualTo(ErrorCode.RECRUITMENT_NOT_FOUND);
            jdbc.update("update member set withdrawal_requested_at = null, withdrawal_id = null where id = ?", author);
        }
        assertThat(part(Instrument.CELLO).accepted()).isZero();
        assertThat(part(Instrument.VIOLA).applied()).isEqualTo(1);
    }

    @Test
    void 서로의_공고에_동시에_지원해도_멈추지_않는다() throws Exception {
        Long other = saveMember();
        Long othersPosting = postings.register(other, request(part(Instrument.CELLO, 1))).id();

        Future<?> second = secondWhileFirstIsOpen(() -> applyAs(other, Instrument.CELLO),
                () -> applications.apply(author, othersPosting, new ApplyRecruitmentRequest(Instrument.CELLO, "m")));

        second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(applications.getMyApplications(author, null, 10).items()).hasSize(1);
    }

    @Test
    void 양쪽_모두_사유를_남기고_취소할_수_있고_자리가_다시_열린다() {
        Long applicant = saveMember();
        Long byApplicant = applyAs(applicant, Instrument.CELLO);
        applications.accept(author, byApplicant);

        RecruitmentApplicationResponse canceled = applications.cancel(applicant, byApplicant, "일정이 겹쳤습니다");
        assertThat(canceled.status()).isEqualTo(RecruitmentApplicationStatus.CANCELED);
        assertThat(canceled.cancellation().by()).isEqualTo(CancelParty.APPLICANT);
        assertThat(part(Instrument.CELLO)).isEqualTo(new RecruitmentPartResponse(Instrument.CELLO, 1, 0, 0, false));

        Long again = applyAs(applicant, Instrument.CELLO);
        applications.accept(author, again);
        assertThat(applications.cancel(author, again, "공연이 취소됐습니다").cancellation().by())
                .isEqualTo(CancelParty.AUTHOR);
        assertThat(applications.getMyApplications(applicant, null, 10).items())
                .as("다시 지원해도 지난 사유가 남는다").extracting(a -> a.cancellation().reason())
                .containsExactly("공연이 취소됐습니다", "일정이 겹쳤습니다");
    }

    @Test
    void 수락되지_않은_지원과_남의_지원은_취소할_수_없다() {
        Long applicant = saveMember();
        Long application = applyAs(applicant, Instrument.CELLO);
        assertThat(errorOf(() -> applications.cancel(applicant, application, "이유")))
                .isEqualTo(ErrorCode.RECRUITMENT_INVALID_APPLICATION_STATE);
        applications.accept(author, application);
        assertThat(errorOf(() -> applications.cancel(saveMember(), application, "이유"))).isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    void 마감한_뒤_취소되면_새_지원은_막지만_기다리던_지원은_수락할_수_있다() {
        Long one = apply(Instrument.CELLO);
        Long two = apply(Instrument.CELLO);
        applications.accept(author, one);
        postings.closePosting(author, posting);
        applications.cancel(author, one, "사정이 생겼습니다");

        assertThat(errorOf(() -> apply(Instrument.CELLO))).isEqualTo(ErrorCode.RECRUITMENT_CLOSED);
        assertThat(applications.accept(author, two).status()).isEqualTo(RecruitmentApplicationStatus.ACCEPTED);
    }

    @Test
    void 공고가_지워져도_지원자는_거두거나_취소할_수_있다() {
        Long waiting = saveMember();
        Long accepted = saveMember();
        Long waitingApplication = applyAs(waiting, Instrument.CELLO);
        Long acceptedApplication = applyAs(accepted, Instrument.VIOLA);
        applications.accept(author, acceptedApplication);
        postings.deletePosting(author, false, posting);

        assertThat(applications.withdraw(waiting, waitingApplication).status())
                .isEqualTo(RecruitmentApplicationStatus.WITHDRAWN);
        RecruitmentApplicationResponse canceled =
                applications.cancel(accepted, acceptedApplication, "공고가 사라졌습니다");
        assertThat(canceled.status()).isEqualTo(RecruitmentApplicationStatus.CANCELED);
        // 지운 공고의 제목은 지원자에게도 보이지 않는다.
        assertThat(canceled.postingTitle()).isNull();
        assertThat(applications.getMyApplications(accepted, null, 20).items())
                .extracting(RecruitmentApplicationResponse::postingTitle).containsOnlyNulls();
    }

    @Test
    void 수정하면_남는_악기는_인원만_바뀌고_빠진_악기는_사라진다() {
        edit(part(Instrument.CELLO, 3), part(Instrument.VIOLIN, 2));

        assertThat(postings.getPosting(posting).parts()).extracting(RecruitmentPartResponse::instrument,
                        RecruitmentPartResponse::headcount)
                .containsExactly(tuple(Instrument.VIOLIN, 2),
                        tuple(Instrument.CELLO, 3));
        assertThat(errorOf(() -> edit(part(Instrument.CELLO, 1), part(Instrument.CELLO, 2))))
                .isEqualTo(ErrorCode.INVALID_INPUT_VALUE);
    }

    private void edit(RecruitmentPartRequest... parts) {
        postings.editPosting(author, posting, request(parts));
    }

    private static RecruitmentPostingRequest request(RecruitmentPartRequest... parts) {
        return new RecruitmentPostingRequest("단원 모집", "설명", List.of(parts), SEOCHO, "서울", PayType.PAID, "협의", null);
    }

    private static RecruitmentPartRequest part(Instrument instrument, Integer headcount) {
        return new RecruitmentPartRequest(instrument, headcount);
    }

    private RecruitmentPartResponse part(Instrument instrument) {
        return postings.getPosting(posting).parts().stream()
                .filter(p -> p.instrument() == instrument).findFirst().orElseThrow();
    }

    private Long apply(Instrument instrument) {
        return applyAs(saveMember(), instrument);
    }

    private Long applyAs(Long applicant, Instrument instrument) {
        return applications.apply(applicant, posting, new ApplyRecruitmentRequest(instrument, "지원합니다")).id();
    }

    private Future<?> secondWhileFirstIsOpen(Callable<?> firstRequest, Callable<?> secondRequest) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        CountDownLatch commit = new CountDownLatch(1);
        Future<?> first = executor.submit(() -> transaction.execute(status -> {
            try {
                firstRequest.call();
                done.countDown();
                return commit.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }));
        assertThat(done.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        Future<?> second = executor.submit(secondRequest);
        LockWaits.awaitOne(jdbc);
        commit.countDown();
        first.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        return second;
    }

    private static Object errorOf(Future<?> request) {
        return errorCode(catchThrowable(() -> request.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)).getCause());
    }

    private static Object errorOf(ThrowingCallable request) {
        return errorCode(catchThrowable(request));
    }

    private static Object errorCode(Throwable thrown) {
        return thrown instanceof BusinessException e ? e.getErrorCode() : thrown;
    }

    private Long saveMember() {
        String name = "u" + UUID.randomUUID().toString().substring(0, 12);
        return memberRepository.save(Member.createLocal(name, "pw", name + "@attacca.com", name)).getId();
    }
}
