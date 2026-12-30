package com.back.domain.verifiedperformer.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.back.domain.verifiedperformer.entity.OwnershipCode;
import com.back.domain.verifiedperformer.entity.VerificationApplication;
import com.back.domain.verifiedperformer.entity.VerificationStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Limit;

@DataJpaTest
class VerificationApplicationRepositoryTest {

    private static final OwnershipCode CODE =
            new OwnershipCode("ATTA-2222-3333-4444", LocalDateTime.of(2026, 12, 30, 12, 0));

    @Autowired
    private VerificationApplicationRepository repository;

    @Test
    void 활성_신청_존재_여부를_상태로_판정한다() {
        repository.save(VerificationApplication.apply(1L, "사유", List.of(), "v1", CODE));

        assertThat(repository.existsByMemberIdAndStatus(1L, VerificationStatus.PENDING)).isTrue();
        assertThat(repository.existsByMemberIdAndStatus(1L, VerificationStatus.APPROVED)).isFalse();
        assertThat(repository.existsByMemberIdAndStatus(2L, VerificationStatus.PENDING)).isFalse();
    }

    @Test
    void 내_최신_신청을_생성순_역순으로_가져온다() {
        VerificationApplication first = repository.save(VerificationApplication.apply(1L, "첫 신청", List.of(), "v1", CODE));
        first.reject(99L, "거절");
        repository.saveAndFlush(first);
        VerificationApplication second = repository.saveAndFlush(
                VerificationApplication.apply(1L, "재신청", List.of(), "v1", CODE));

        VerificationApplication latest =
                repository.findTopByMemberIdOrderByCreatedAtDescIdDesc(1L).orElseThrow();

        assertThat(latest.getId()).isEqualTo(second.getId());
        assertThat(latest.getStatement()).isEqualTo("재신청");
    }

    @Test
    void 이력이_없으면_최신_신청은_비어있다() {
        assertThat(repository.findTopByMemberIdOrderByCreatedAtDescIdDesc(404L)).isEmpty();
    }

    @Test
    void 상태별_목록을_페이징으로_가져온다() {
        repository.save(VerificationApplication.apply(1L, "대기1", List.of(), "v1", CODE));
        repository.save(VerificationApplication.apply(2L, "대기2", List.of(), "v1", CODE));
        VerificationApplication approved = VerificationApplication.apply(3L, "승인건", List.of(), "v1", CODE);
        approved.approve("연주자", 99L, CODE.code(), "확인", CODE.expiresAt().minusDays(1));
        repository.save(approved);

        List<VerificationApplication> pending = repository
                .findByStatusAndIdLessThanOrderByIdDesc(VerificationStatus.PENDING, Long.MAX_VALUE, Limit.of(10));

        assertThat(pending).hasSize(2);
        assertThat(pending).allMatch(a -> a.getStatus() == VerificationStatus.PENDING);
    }

    @Test
    void 상태와_회원_id로_인증_대상을_배치_조회한다() {
        repository.save(VerificationApplication.grantByAdmin(1L, "연주자", 99L, "승인", "확인"));
        repository.save(VerificationApplication.apply(2L, "대기", List.of(), "v1", CODE));

        assertThat(repository.findMemberIdsByStatus(Set.of(1L, 2L, 3L),
                VerificationStatus.APPROVED)).containsExactly(1L);
    }
}
