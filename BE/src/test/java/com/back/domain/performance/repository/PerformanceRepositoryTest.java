package com.back.domain.performance.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.back.domain.performance.entity.Performance;
import com.back.global.common.TimeCursor;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Limit;

@DataJpaTest
class PerformanceRepositoryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 30, 19, 30);
    private static final TimeCursor FROM_NOW = new TimeCursor(NOW, 0L);
    private static final LocalDateTime FOREVER = TimeCursor.LATEST.at();
    private static final Limit ALL = Limit.of(100);

    @Autowired PerformanceRepository repository;
    @Autowired EntityManager em;

    private Performance save(LocalDateTime when) {
        return repository.save(Performance.create(1L, "공연", null, when, "홀", null, null, null));
    }

    private List<Performance> upcoming() {
        return repository.findAfter(FROM_NOW, FOREVER, ALL);
    }

    @Test
    void 미삭제_단건만_조회된다() {
        Performance saved = save(NOW.plusDays(1));
        assertThat(repository.findByIdAndDeletedAtIsNull(saved.getId())).isPresent();
        assertThat(repository.findActiveByIdForUpdate(saved.getId())).isPresent();

        saved.delete();
        repository.saveAndFlush(saved);
        assertThat(repository.findByIdAndDeletedAtIsNull(saved.getId())).isEmpty();
        assertThat(repository.findActiveByIdForUpdate(saved.getId())).isEmpty();
    }

    @Test
    void 지금_시작하는_공연은_다가오는_공연이고_지난_공연이_아니다() {
        Performance old = save(NOW.minusDays(10));
        Performance recent = save(NOW.minusDays(1));
        Performance starting = save(NOW);
        Performance later = save(NOW.plusDays(10));

        assertThat(upcoming()).containsExactly(starting, later);
        assertThat(repository.findBefore(FROM_NOW, ALL)).containsExactly(recent, old);
    }

    @Test
    void 범위의_끝은_포함하지_않는다() {
        Performance inside = save(NOW.plusDays(1));
        save(NOW.plusDays(2));

        assertThat(repository.findAfter(FROM_NOW, NOW.plusDays(2), ALL)).containsExactly(inside);
    }

    @Test
    void 시각이_같은_공연도_이어_읽을_때_겹치거나_빠지지_않는다() {
        List<Performance> coming = new ArrayList<>();
        List<Performance> gone = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            coming.add(save(NOW.plusDays(1)));
            gone.add(save(NOW.minusDays(1)));
        }

        assertThat(readAll(cursor -> repository.findAfter(cursor, FOREVER, Limit.of(2)))).isEqualTo(coming);
        assertThat(readAll(cursor -> repository.findBefore(cursor, Limit.of(2)))).isEqualTo(gone.reversed());
    }

    private static List<Performance> readAll(Function<TimeCursor, List<Performance>> read) {
        List<Performance> all = new ArrayList<>();
        TimeCursor cursor = FROM_NOW;
        for (List<Performance> page = read.apply(cursor); !page.isEmpty(); page = read.apply(cursor)) {
            all.addAll(page);
            Performance last = page.getLast();
            cursor = new TimeCursor(last.getPerformedAt(), last.getId());
        }
        return all;
    }

    @Test
    void 삭제하거나_취소한_공연은_어느_목록에도_없다() {
        Performance alive = save(NOW.plusDays(1));
        save(NOW.plusDays(2)).delete();
        save(NOW.plusDays(3)).cancel("대관 취소");
        save(NOW.minusDays(1)).cancel("연주자 부상");
        repository.flush();

        assertThat(upcoming()).containsExactly(alive);
        assertThat(repository.findBefore(FROM_NOW, ALL)).isEmpty();
    }

    @Test
    void 이전_일정은_바뀐_순서대로_읽힌다() {
        Performance performance = save(NOW);
        performance.edit("공연", null, NOW.plusDays(1), "홀", null, null, null);
        performance.edit("공연", null, NOW.plusDays(1), "다른 홀", null, null, null);
        repository.flush();
        em.clear();

        assertThat(repository.findById(performance.getId()).orElseThrow().getScheduleChanges())
                .extracting(change -> change.getPerformedAt() + " " + change.getVenue())
                .containsExactly(NOW + " 홀", NOW.plusDays(1) + " 홀");
    }
}
