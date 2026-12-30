package com.back.domain.notification.repository;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * 보낼 메일의 줄. 여러 서버가 함께 꺼내도 한 통을 한 곳만 맡는다.
 *
 * <p>꺼낼 때 시도 횟수를 올리고 다음 시도 시각을 {@link #LEASE}만큼 미룬다. 맡은 서버가 꺼지면 그 시각이 지난 뒤
 * 다른 서버가 다시 맡는다. 결과는 꺼낼 때의 시도 횟수가 그대로일 때만 적어, 늦게 끝난 앞의 시도가 뒤의 결과를
 * 덮지 않는다.
 */
@Repository
@RequiredArgsConstructor
@Transactional
public class NotificationEmailQueue {

    public static final int MAX_ATTEMPTS = 5;
    /** 한 통을 보내는 데 걸릴 수 있는 시간보다 길어야 한다. */
    static final Duration LEASE = Duration.ofMinutes(5);
    /** 이보다 늦은 메일은 보내지 않는다. 오래 멈췄다가 돌아왔을 때 지난 소식을 쏟아 내지 않는다. */
    static final Duration EXPIRY = Duration.ofHours(24);

    private final JdbcClient jdbc;

    /** 맡은 메일. {@code attempt}는 1부터 센다. */
    public record Claim(Long notificationId, int attempt) {
    }

    public void add(Long notificationId, LocalDateTime now) {
        jdbc.sql("insert into notification_email (notification_id, status, attempts, next_attempt_at, created_at) "
                + "values (?, 'PENDING', 0, ?, ?)").params(notificationId, now, now).update();
    }

    /** 너무 늦은 메일과, 마지막 시도를 맡은 서버가 꺼진 메일을 끝낸다. 실패로 끝낸 수를 돌려준다. */
    public int closeStale(LocalDateTime now) {
        int failed = jdbc.sql("update notification_email set status = 'FAILED' "
                + "where status = 'PENDING' and attempts >= ? and next_attempt_at <= ?").params(MAX_ATTEMPTS, now).update();
        jdbc.sql("update notification_email set status = 'SKIPPED' "
                + "where status = 'PENDING' and created_at < ? and next_attempt_at <= ?").params(now.minus(EXPIRY), now).update();
        return failed;
    }

    public Optional<Claim> claim(LocalDateTime now) {
        return jdbc.sql("""
                update notification_email set attempts = attempts + 1, next_attempt_at = :leaseEnd
                where notification_id = (
                    select notification_id from notification_email
                    where status = 'PENDING' and next_attempt_at <= :now and attempts < :max and created_at >= :oldest
                    order by next_attempt_at, notification_id limit 1 for update skip locked)
                returning notification_id, attempts""")
                .param("leaseEnd", now.plus(LEASE)).param("now", now).param("max", MAX_ATTEMPTS)
                .param("oldest", now.minus(EXPIRY))
                .query((row, index) -> new Claim(row.getLong(1), row.getInt(2))).optional();
    }

    public void sent(Claim claim) {
        finish(claim, "SENT");
    }

    public void skip(Claim claim) {
        finish(claim, "SKIPPED");
    }

    /** 다른 서버가 먼저 끝냈으면 false. */
    public boolean fail(Claim claim) {
        return finish(claim, "FAILED");
    }

    public void retryAt(Claim claim, LocalDateTime when) {
        jdbc.sql("update notification_email set next_attempt_at = ? "
                + "where notification_id = ? and attempts = ? and status = 'PENDING'")
                .params(when, claim.notificationId(), claim.attempt()).update();
    }

    private boolean finish(Claim claim, String status) {
        return jdbc.sql("update notification_email set status = ? "
                + "where notification_id = ? and attempts = ? and status = 'PENDING'")
                .params(status, claim.notificationId(), claim.attempt()).update() > 0;
    }
}
