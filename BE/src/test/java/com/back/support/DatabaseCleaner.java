package com.back.support;

import com.zaxxer.hikari.HikariDataSource;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.TestExecutionListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 테스트 클래스가 끝날 때마다 모든 테이블을 비운다. 마이그레이션이 채우는 기준 자료(region)는 남긴다.
 *
 * <p>한 프로세스의 테스트는 PostgreSQL 하나를 함께 쓴다. 실제로 커밋하는 테스트가 남긴 행이
 * 다음 클래스에 보이면 실행 순서에 따라 결과가 달라진다. {@code META-INF/spring.factories}로 등록해 따로 붙일 것이 없다.
 */
public class DatabaseCleaner implements TestExecutionListener {

    @Override
    public void afterTestClass(TestContext testContext) throws Exception {
        if (!testContext.hasApplicationContext()) {
            return;
        }
        var context = testContext.getApplicationContext();
        // 설정값이 아니라 실제로 연결한 주소를 본다. 테스트 컨테이너가 아니면 절대 지우지 않는다.
        if (context.getBeanProvider(DataSource.class).getIfAvailable() instanceof HikariDataSource dataSource
                && dataSource.getJdbcUrl().startsWith("jdbc:tc:")) {
            truncateAll(dataSource);
        }
    }

    private void truncateAll(DataSource dataSource) {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        new TransactionTemplate(new JdbcTransactionManager(dataSource)).executeWithoutResult(status -> {
            List<String> tables = jdbc.queryForList("select 'public.' || quote_ident(tablename) from pg_tables "
                    + "where schemaname = 'public' and tablename not in ('flyway_schema_history', 'region')", String.class);
            // 끝나지 않은 트랜잭션이 있으면 무한정 기다리지 않고 실패로 알린다.
            jdbc.execute("set local lock_timeout = '10s'");
            jdbc.execute("truncate " + String.join(", ", tables));
        });
    }
}
