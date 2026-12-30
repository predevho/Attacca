package com.back.domain.notification.repository;

import com.back.domain.notification.entity.EmailTopic;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** 회원이 받지 않기로 한 메일 묶음. */
@Repository
@RequiredArgsConstructor
@Transactional
public class EmailOptOuts {

    private final JdbcClient jdbc;

    public Set<EmailTopic> of(Long memberId) {
        return jdbc.sql("select topic from notification_email_opt_out where member_id = ?").param(memberId)
                .query(EmailTopic.class).set();
    }

    public void set(Long memberId, EmailTopic topic, boolean optedOut) {
        jdbc.sql(optedOut
                ? "insert into notification_email_opt_out (member_id, topic) values (?, ?) on conflict do nothing"
                : "delete from notification_email_opt_out where member_id = ? and topic = ?")
                .params(memberId, topic.name()).update();
    }

    public void deleteFor(Long memberId) {
        jdbc.sql("delete from notification_email_opt_out where member_id = ?").param(memberId).update();
    }
}
