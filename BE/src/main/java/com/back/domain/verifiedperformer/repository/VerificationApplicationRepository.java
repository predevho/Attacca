package com.back.domain.verifiedperformer.repository;

import com.back.domain.verifiedperformer.entity.VerificationApplication;
import com.back.domain.verifiedperformer.entity.VerificationStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VerificationApplicationRepository
        extends JpaRepository<VerificationApplication, Long> {

    /** 활성 신청 유일성/뱃지 판정용. 특정 회원에게 해당 상태 레코드가 있는지. */
    boolean existsByMemberIdAndStatus(Long memberId, VerificationStatus status);

    Optional<VerificationApplication> findByMemberIdAndStatus(Long memberId, VerificationStatus status);

    List<VerificationApplication> findByMemberId(Long memberId);

    /** 회원 행을 잠그기 전에는 신청을 엔티티로 읽지 않는다. 먼저 읽으면 잠근 뒤에도 옛 상태가 나온다. */
    @Query("select a.memberId from VerificationApplication a where a.id = :id")
    Optional<Long> findMemberId(@Param("id") Long id);

    /** 지금 인증이 유효하고 그 인증에서 프로필 공개에 동의한 회원. 회수된 옛 인증의 동의는 세지 않는다. */
    @Query("select a.memberId from VerificationApplication a where a.memberId in :ids "
            + "and a.status = VerificationStatus.APPROVED and a.publicConsentedAt is not null")
    List<Long> findPublicMemberIds(@Param("ids") Collection<Long> ids);

    /**
     * 내 최신 신청 상태 조회용. 재신청으로 여러 이력이 있으면 가장 최근 것.
     * createdAt 이 동일한 경우(같은 순간 저장)까지 결정적으로 정렬하도록 id 로 타이브레이크한다.
     */
    Optional<VerificationApplication> findTopByMemberIdOrderByCreatedAtDescIdDesc(Long memberId);

    /** 어드민 상태별 신청 목록. 번호는 신청한 순서대로 오른다. */
    List<VerificationApplication> findByStatusAndIdLessThanOrderByIdDesc(VerificationStatus status, Long before,
            Limit limit);

    /** 주어진 회원 id 중 특정 상태 레코드가 있는 회원 id를 배치로 조회한다. */
    @Query(
            "select distinct a.memberId from VerificationApplication a "
            + "where a.status = :status "
            + "and a.memberId in :ids")
    List<Long> findMemberIdsByStatus(@Param("ids") Collection<Long> ids,
            @Param("status") VerificationStatus status);
}
