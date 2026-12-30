package com.back.support;

import java.time.Duration;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;

/** 다른 트랜잭션이 정말 DB 잠금에서 기다리는지 PostgreSQL에 물어본다. 시간이 흐른 것만으로 짐작하지 않는다. */
public final class LockWaits {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private LockWaits() {
    }

    public static void awaitOne(JdbcTemplate jdbc) throws InterruptedException {
        await(jdbc, 1);
    }

    /** {@code count}개가 함께 기다릴 때까지 본다. */
    public static void await(JdbcTemplate jdbc, int count) throws InterruptedException {
        Instant end = Instant.now().plus(TIMEOUT);
        while (Instant.now().isBefore(end)) {
            // 한 트랜잭션 안에서는 처음 읽은 연결 목록이 그대로 나온다. 매번 새로 읽는다.
            jdbc.execute("select pg_stat_clear_snapshot()");
            Integer waiting = jdbc.queryForObject("select count(*) from pg_stat_activity "
                    + "where datname = current_database() and cardinality(pg_blocking_pids(pid)) > 0", Integer.class);
            if (waiting != null && waiting >= count) {
                return;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("잠금을 기다리는 트랜잭션이 " + count + "개가 되지 않는다");
    }
}
