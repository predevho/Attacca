package com.back.domain.recruitment.repository;

import com.back.global.config.JpaAuditingConfig;
import org.springframework.context.annotation.Import;
import com.back.domain.recruitment.entity.PayType;
import com.back.domain.recruitment.entity.RecruitmentDetails;
import com.back.global.common.TimeCursor;
import org.springframework.data.domain.Limit;
import com.back.domain.recruitment.dto.RecruitmentSearch;
import com.back.domain.recruitment.dto.RecruitmentScope;
import static com.back.support.TestRecruitment.details;
import static com.back.support.TestRecruitment.parts;
import static org.assertj.core.api.Assertions.assertThat;

import com.back.domain.member.entity.Instrument;
import com.back.domain.recruitment.entity.RecruitmentApplication;
import com.back.domain.recruitment.entity.RecruitmentApplicationStatus;
import com.back.domain.recruitment.entity.RecruitmentPosting;
import com.back.domain.recruitment.entity.RecruitmentStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

@DataJpaTest
@Import(JpaAuditingConfig.class)
class RecruitmentRepositoryTest {

    @Autowired RecruitmentPostingRepository postingRepository;
    @Autowired RecruitmentApplicationRepository applicationRepository;

    private RecruitmentPosting save(Set<Instrument> instruments, LocalDateTime deadline,
            boolean closed) {
        RecruitmentPosting p = RecruitmentPosting.create(1L,
                details("구인", parts(1, instruments.toArray(Instrument[]::new)), deadline));
        if (closed) {
            p.close();
        }
        return postingRepository.save(p);
    }

    private List<RecruitmentPosting> search(RecruitmentScope scope, Instrument instrument, LocalDateTime now) {
        return postingRepository.search(new RecruitmentSearch(scope, instrument, null, null), null, Set.of(), now,
                TimeCursor.LATEST, Limit.of(10));
    }

    @Test
    void 지역과_보수로_거르고_악기_조건과_함께_쓴다() {
        RecruitmentPosting seocho = save(Set.of(Instrument.CELLO), null, false);
        RecruitmentPosting busan = postingRepository.save(RecruitmentPosting.create(1L, new RecruitmentDetails(
                "부산", null, parts(1, Instrument.CELLO, Instrument.VIOLA), "26", null, PayType.UNPAID, null, null)));
        RecruitmentPosting old = postingRepository.save(RecruitmentPosting.create(1L, new RecruitmentDetails(
                "지역을 고르기 전의 공고", null, parts(1, Instrument.CELLO), null, "서울", null, null, null)));

        assertThat(filter(null, null, null)).containsExactly(old, busan, seocho);
        assertThat(filter(null, Set.of("11", "11650"), null)).containsExactly(seocho);
        assertThat(filter(null, null, PayType.UNPAID)).containsExactly(busan);
        assertThat(filter(Instrument.VIOLA, Set.of("26"), PayType.UNPAID)).containsExactly(busan);
        assertThat(filter(Instrument.VIOLA, Set.of("11650"), null)).isEmpty();
    }

    private List<RecruitmentPosting> filter(Instrument instrument, Set<String> regions, PayType payType) {
        return postingRepository.search(new RecruitmentSearch(RecruitmentScope.ALL, instrument, null, payType),
                regions, Set.of(), LocalDateTime.now(), TimeCursor.LATEST, Limit.of(10));
    }

    @Test
    void OPEN은_모집중이면서_악기_필터를_적용한다() {
        save(Set.of(Instrument.CELLO), LocalDateTime.now().plusDays(3), false); // open, cello
        save(Set.of(Instrument.VIOLIN), LocalDateTime.now().plusDays(3), false); // open, violin
        save(Set.of(Instrument.CELLO), LocalDateTime.now().minusDays(1), false); // deadline 지남 → 제외
        save(Set.of(Instrument.CELLO), LocalDateTime.now().plusDays(3), true); // CLOSED → 제외

        var all = search(RecruitmentScope.OPEN, null, LocalDateTime.now());
        var cello = search(RecruitmentScope.OPEN, Instrument.CELLO, LocalDateTime.now());

        assertThat(all).hasSize(2);
        assertThat(cello).hasSize(1);
    }

    @Test
    void CLOSED는_수동마감_또는_마감일지남을_포함한다() {
        save(Set.of(Instrument.CELLO), LocalDateTime.now().plusDays(3), false); // open → 제외
        save(Set.of(Instrument.CELLO), LocalDateTime.now().minusDays(1), false); // 마감일 지남
        save(Set.of(Instrument.CELLO), LocalDateTime.now().plusDays(3), true); // CLOSED

        var closed = search(RecruitmentScope.CLOSED, null, LocalDateTime.now());

        assertThat(closed).hasSize(2);
    }

    @Test
    void 상시모집_deadline_null은_OPEN에_포함된다() {
        save(Set.of(Instrument.PIANO), null, false);

        var open = search(RecruitmentScope.OPEN, null, LocalDateTime.now());

        assertThat(open).hasSize(1);
    }

    @Test
    void 활성지원_존재판정과_목록조회() {
        applicationRepository.save(RecruitmentApplication.apply(100L, 200L, Instrument.CELLO, "m1"));
        applicationRepository.save(RecruitmentApplication.apply(100L, 201L, Instrument.CELLO, "m2"));

        boolean exists = applicationRepository.existsByPostingIdAndApplicantIdAndStatusIn(
                100L, 200L,
                List.of(RecruitmentApplicationStatus.PENDING, RecruitmentApplicationStatus.ACCEPTED));
        var byPosting = applicationRepository.findByPosting(100L, TimeCursor.LATEST, Limit.of(10));
        var byApplicant = applicationRepository.findByApplicant(200L, TimeCursor.LATEST, Limit.of(10));

        assertThat(exists).isTrue();
        assertThat(byPosting).hasSize(2);
        assertThat(byApplicant).hasSize(1);
    }

    @Test
    void ALL은_삭제된공고를_제외하고_악기필터를_적용한다() {
        save(Set.of(Instrument.CELLO), LocalDateTime.now().plusDays(3), false); // open
        save(Set.of(Instrument.CELLO), LocalDateTime.now().plusDays(3), true); // closed
        save(Set.of(Instrument.CELLO), LocalDateTime.now().minusDays(1), false); // 마감일 지남
        RecruitmentPosting deleted = save(Set.of(Instrument.CELLO),
                LocalDateTime.now().plusDays(3), false);
        deleted.delete();
        postingRepository.save(deleted);

        var all = search(RecruitmentScope.ALL, null, LocalDateTime.now());
        var violin = search(RecruitmentScope.ALL, Instrument.VIOLIN, LocalDateTime.now());

        assertThat(all).hasSize(3);
        assertThat(violin).hasSize(0);
        assertThat(all).noneMatch(p -> p.getId().equals(deleted.getId()));
    }

    @Test
    void deadline이_now와_정확히_같으면_CLOSED로_분류된다() {
        // 고정된 초 단위 리터럴을 쓴다: LocalDateTime.now()의 초 이하 정밀도가
        // 저장 컬럼과 JPQL :now 파라미터 바인딩 사이에서 동일하게 왕복하지 않아
        // 경계(==) 비교가 비결정적이 되는 문제를 피한다.
        LocalDateTime now = LocalDateTime.of(2026, 6, 1, 12, 0, 0);
        save(Set.of(Instrument.CELLO), now, false);

        var open = search(RecruitmentScope.OPEN, null, now);
        var closed = search(RecruitmentScope.CLOSED, null, now);

        assertThat(open).hasSize(0);
        assertThat(closed).hasSize(1);
    }

    @Test
    void 철회된_지원은_활성지원_존재판정에서_제외된다() {
        RecruitmentApplication application = RecruitmentApplication.apply(300L, 400L, Instrument.CELLO, "m1");
        application.withdraw();
        applicationRepository.save(application);

        boolean exists = applicationRepository.existsByPostingIdAndApplicantIdAndStatusIn(
                300L, 400L,
                List.of(RecruitmentApplicationStatus.PENDING, RecruitmentApplicationStatus.ACCEPTED));

        assertThat(exists).isFalse();
    }
}
