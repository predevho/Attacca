package com.back.domain.recruitment.repository;

import static com.back.support.TestRecruitment.details;
import static com.back.support.TestRecruitment.parts;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.support.TestFiles;
import com.back.domain.member.entity.Instrument;
import com.back.domain.recruitment.entity.RecruitmentPosting;
import com.back.domain.recruitment.entity.RecruitmentPostingAttachment;
import com.back.global.config.JpaAuditingConfig;
import com.back.global.storage.metadata.FileMetadata;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import(JpaAuditingConfig.class)
class RecruitmentPostingAttachmentRepositoryTest {

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void 같은_파일은_구인_공고에_두번_연결할_수_없다() {
        FileMetadata file = entityManager.persist(TestFiles.attached(
                "recruitment/2026/09/22/a.pdf", "a.pdf", "application/pdf", 10L, 7L));
        RecruitmentPosting first = entityManager.persist(RecruitmentPosting.create(
                7L, details("첫 공고", parts(1, Instrument.VIOLIN), null)));
        RecruitmentPosting second = entityManager.persist(RecruitmentPosting.create(
                7L, details("둘째 공고", parts(1, Instrument.VIOLIN), null)));
        entityManager.persist(RecruitmentPostingAttachment.create(first, file, 0));
        entityManager.flush();

        assertThatThrownBy(() -> {
            entityManager.persist(RecruitmentPostingAttachment.create(second, file, 0));
            entityManager.flush();
        })
                .isInstanceOf(ConstraintViolationException.class);
    }
}
