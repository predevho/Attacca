package com.back.domain.recruitment.entity;

import static com.back.support.TestRecruitment.details;
import com.back.domain.recruitment.entity.RecruitmentPart;
import static com.back.support.TestRecruitment.parts;
import static org.assertj.core.api.Assertions.assertThat;

import com.back.domain.member.entity.Instrument;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class RecruitmentPostingTest {

    private RecruitmentPosting posting(LocalDateTime deadline) {
        return RecruitmentPosting.create(1L,
                details("첼로 구합니다", parts(2, Instrument.CELLO, Instrument.VIOLA), deadline));
    }

    @Test
    void 생성되면_OPEN이고_필드가_담긴다() {
        RecruitmentPosting p = posting(LocalDateTime.now().plusDays(7));

        assertThat(p.getStatus()).isEqualTo(RecruitmentStatus.OPEN);
        assertThat(p.getAuthorId()).isEqualTo(1L);
        assertThat(p.getParts()).extracting(RecruitmentPart::getInstrument).containsExactlyInAnyOrder(Instrument.CELLO, Instrument.VIOLA);
        assertThat(p.getParts()).extracting(RecruitmentPart::getHeadcount).containsOnly(2);
        assertThat(p.isDeleted()).isFalse();
    }

    @Test
    void edit는_본문을_전체교체한다() {
        RecruitmentPosting p = posting(LocalDateTime.now().plusDays(7));

        p.edit(new RecruitmentDetails("바이올린 구함", "바뀐 설명", parts(1, Instrument.VIOLIN),
                "26", null, PayType.UNPAID, null, null));

        assertThat(p.getTitle()).isEqualTo("바이올린 구함");
        assertThat(p.getRegionCode()).isEqualTo("26");
        assertThat(p.getPayType()).isEqualTo(PayType.UNPAID);
        assertThat(p.getFee()).isNull();
        assertThat(p.getParts()).extracting(RecruitmentPart::getInstrument).containsExactly(Instrument.VIOLIN);
        assertThat(p.getParts()).extracting(RecruitmentPart::getHeadcount).containsOnly(1);
        assertThat(p.getDeadline()).isNull();
    }

    @Test
    void close하면_CLOSED이고_isClosed는_true() {
        RecruitmentPosting p = posting(LocalDateTime.now().plusDays(7));

        p.close();

        assertThat(p.getStatus()).isEqualTo(RecruitmentStatus.CLOSED);
        assertThat(p.isClosed(LocalDateTime.now())).isTrue();
    }

    @Test
    void deadline이_지나면_OPEN이어도_isClosed는_true() {
        RecruitmentPosting past = posting(LocalDateTime.now().minusDays(1));
        RecruitmentPosting future = posting(LocalDateTime.now().plusDays(1));
        RecruitmentPosting always = posting(null);

        assertThat(past.isClosed(LocalDateTime.now())).isTrue();
        assertThat(future.isClosed(LocalDateTime.now())).isFalse();
        assertThat(always.isClosed(LocalDateTime.now())).isFalse();
    }

    @Test
    void delete하면_isDeleted가_true() {
        RecruitmentPosting p = posting(null);

        p.delete();

        assertThat(p.isDeleted()).isTrue();
    }
}
