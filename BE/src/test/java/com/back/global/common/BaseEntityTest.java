package com.back.global.common;

import static org.assertj.core.api.Assertions.assertThat;

import com.back.domain.chat.entity.ChatMessage;
import com.back.global.config.JpaAuditingConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import(JpaAuditingConfig.class)
class BaseEntityTest {

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void persist_populatesCreatedAtAndUpdatedAt() {
        ChatMessage saved = entityManager.persistFlushFind(ChatMessage.create(1L, 2L, "안녕하세요"));

        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
    }
}
