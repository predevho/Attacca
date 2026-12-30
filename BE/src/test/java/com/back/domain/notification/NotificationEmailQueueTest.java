package com.back.domain.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.back.domain.notification.repository.NotificationEmailQueue;
import com.back.domain.notification.repository.NotificationEmailQueue.Claim;
import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/** 여러 서버가 메일을 나눠 맡거나 맡은 서버가 꺼졌을 때. */
@SpringBootTest
@ActiveProfiles("test")
class NotificationEmailQueueTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 30, 12, 0);

    @Autowired NotificationEmailQueue queue;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;

    private Long id;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from notification");
        id = add(1);
    }

    private Long add(int source) {
        Long created = jdbc.queryForObject("insert into notification (recipient_id, type, source_id, created_at) "
                + "values (1, 'RECRUITMENT_ACCEPTED', ?, now()) returning id", Long.class, source);
        queue.add(created, NOW);
        return created;
    }

    private String status() {
        return jdbc.queryForObject("select status from notification_email where notification_id = ?", String.class, id);
    }

    @Test
    void 한_곳이_맡은_메일은_임대가_끝나기_전에는_다른_곳이_맡지_않는다() {
        assertThat(queue.claim(NOW)).contains(new Claim(id, 1));
        assertThat(queue.claim(NOW.plusMinutes(4))).isEmpty();
        assertThat(queue.claim(NOW.plusMinutes(5))).contains(new Claim(id, 2));
    }

    @Test
    void 동시에_꺼내면_서로_다른_메일을_맡는다() {
        Long other = add(2);

        tx.executeWithoutResult(status -> {
            assertThat(queue.claim(NOW)).contains(new Claim(id, 1));
            assertThat(CompletableFuture.supplyAsync(() -> queue.claim(NOW)).orTimeout(5, TimeUnit.SECONDS).join())
                    .contains(new Claim(other, 1));
        });
    }

    @Test
    void 늦게_끝난_앞의_시도가_뒤의_결과를_덮지_않는다() {
        Claim slow = queue.claim(NOW).orElseThrow();
        Claim second = queue.claim(NOW.plusMinutes(5)).orElseThrow();
        queue.retryAt(slow, NOW);
        assertThat(queue.claim(NOW.plusMinutes(6))).as("뒤의 시도가 아직 맡고 있다").isEmpty();

        queue.sent(second);
        assertThat(queue.fail(slow)).isFalse();
        assertThat(status()).isEqualTo("SENT");
    }

    @Test
    void 마지막_시도를_맡은_서버가_꺼지면_실패로_끝낸다() {
        LocalDateTime when = NOW;
        for (int i = 1; i <= NotificationEmailQueue.MAX_ATTEMPTS; i++, when = when.plusMinutes(5)) {
            assertThat(queue.claim(when)).contains(new Claim(id, i));
        }
        assertThat(queue.closeStale(when.minusMinutes(1))).isZero();
        assertThat(status()).as("아직 보내는 중일 수 있다").isEqualTo("PENDING");

        assertThat(queue.closeStale(when)).as("실패로 끝낸 수를 센다").isEqualTo(1);
        assertThat(status()).isEqualTo("FAILED");
        assertThat(queue.claim(when)).isEmpty();
    }

    @Test
    void 하루가_지난_메일은_보내지_않는다() {
        queue.closeStale(NOW.plusHours(24));
        assertThat(status()).isEqualTo("PENDING");

        LocalDateTime late = NOW.plusHours(24).plusSeconds(1);
        assertThat(queue.claim(late)).as("정리한 뒤 차례를 기다리다 넘겨도 맡지 않는다").isEmpty();
        queue.closeStale(late);
        assertThat(status()).isEqualTo("SKIPPED");
    }
}
