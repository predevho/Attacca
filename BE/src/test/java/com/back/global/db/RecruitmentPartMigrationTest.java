package com.back.global.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 악기별 인원이 생기기 전의 공고와 지원을 V6이 어떻게 옮기는지. 따로 만든 스키마에서 옛 상태부터 올린다. */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class RecruitmentPartMigrationTest {

    private static final String SCHEMA = "recruitment_part_migration";

    @Autowired DataSource dataSource;

    private SingleConnectionDataSource connection;
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() throws Exception {
        new JdbcTemplate(dataSource).execute("drop schema if exists " + SCHEMA + " cascade");
        migrate("5");
        connection = new SingleConnectionDataSource(dataSource.getConnection(), true);
        jdbc = new JdbcTemplate(connection);
        jdbc.execute("set search_path to " + SCHEMA);
    }

    @AfterEach
    void tearDown() {
        jdbc.execute("set search_path to public");
        jdbc.execute("drop schema " + SCHEMA + " cascade");
        connection.destroy();
    }

    @Test
    void 악기가_하나면_인원과_지원을_그_악기로_옮긴다() {
        posting(1, 3, "CELLO");
        application(1, "PENDING");
        posting(2, 1, "VIOLIN");
        application(2, "ACCEPTED");
        application(2, "ACCEPTED");
        posting(3, 4, "VIOLIN", "VIOLA");
        posting(4, null, "HARP");

        migrate("6");

        assertThat(jdbc.queryForList("select headcount from recruitment_part order by posting_id, instrument",
                Integer.class)).as("이미 더 수락했으면 그 수를 따르고, 악기가 여럿이면 미정으로 둔다")
                .containsExactly(3, 2, null, null, null);
        assertThat(jdbc.queryForList("select instrument from recruitment_application order by posting_id",
                String.class)).containsExactly("CELLO", "VIOLIN", "VIOLIN");
    }

    @Test
    void 어느_악기인지_모르는_지원이_있으면_짐작하지_않고_멈춘다() {
        posting(1, 2, "VIOLIN", "VIOLA");
        application(1, "PENDING");

        assertThatThrownBy(() -> migrate("6")).hasMessageContaining("악기를 정할 수 없는 옛 지원");
    }

    private void migrate(String target) {
        Flyway.configure().dataSource(dataSource).schemas(SCHEMA).defaultSchema(SCHEMA).target(target)
                .load().migrate();
    }

    private void posting(int id, Integer recruitCount, String... instruments) {
        jdbc.update("insert into recruitment_posting (id, author_id, title, recruit_count, status) "
                + "values (?, 1, '모집', ?, 'OPEN')", id, recruitCount);
        List.of(instruments).forEach(instrument -> jdbc.update(
                "insert into recruitment_posting_instrument (posting_id, instrument) values (?, ?)", id, instrument));
    }

    private int applicant;

    private void application(int postingId, String status) {
        jdbc.update("insert into recruitment_application (posting_id, applicant_id, message, status) "
                + "values (?, ?, '지원합니다', ?)", postingId, ++applicant, status);
    }
}
