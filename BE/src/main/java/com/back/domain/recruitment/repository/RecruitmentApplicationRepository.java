package com.back.domain.recruitment.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import com.back.domain.recruitment.dto.RecruitmentPartCount;
import com.back.domain.recruitment.dto.RecruitmentApplicationRef;
import com.back.domain.recruitment.entity.RecruitmentApplication;
import com.back.domain.recruitment.entity.RecruitmentApplicationStatus;
import java.util.Collection;
import java.util.Optional;
import com.back.global.common.TimeCursor;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecruitmentApplicationRepository
        extends JpaRepository<RecruitmentApplication, Long> {

    /** 활성 지원(PENDING/ACCEPTED) 유일성 판정용. */
    boolean existsByPostingIdAndApplicantIdAndStatusIn(Long postingId, Long applicantId,
            Collection<RecruitmentApplicationStatus> statuses);

    /** 두 회원 가운데 한 명이 다른 한 명의 공고에 낸, 대기 중이거나 수락된 지원이 있는가. 지운 공고는 뺀다. */
    @Query("select count(a) > 0 from RecruitmentApplication a join RecruitmentPosting p on p.id = a.postingId "
            + "where ((p.authorId = :memberId and a.applicantId = :otherId) "
            + "or (p.authorId = :otherId and a.applicantId = :memberId)) and p.deletedAt is null "
            + "and a.status in (com.back.domain.recruitment.entity.RecruitmentApplicationStatus.PENDING, "
            + "com.back.domain.recruitment.entity.RecruitmentApplicationStatus.ACCEPTED)")
    boolean existsActiveBetween(@Param("memberId") Long memberId, @Param("otherId") Long otherId);

    @Query("select new com.back.domain.recruitment.dto.RecruitmentApplicationRef(a.postingId, a.applicantId) "
            + "from RecruitmentApplication a where a.id = :id")
    Optional<RecruitmentApplicationRef> findRefById(@Param("id") Long id);

    /** 공고들의 악기별 확정 인원과 살아 있는 지원 수를 한 번에 센다. 지원이 없는 악기는 나오지 않는다. */
    @Query("select new com.back.domain.recruitment.dto.RecruitmentPartCount(a.postingId, a.instrument, "
            + "sum(case when a.status = com.back.domain.recruitment.entity.RecruitmentApplicationStatus.ACCEPTED "
            + "then 1L else 0L end), count(a)) "
            + "from RecruitmentApplication a where a.postingId in :postingIds "
            + "and a.status in (com.back.domain.recruitment.entity.RecruitmentApplicationStatus.PENDING, "
            + "com.back.domain.recruitment.entity.RecruitmentApplicationStatus.ACCEPTED) "
            + "group by a.postingId, a.instrument")
    List<RecruitmentPartCount> countActiveByPart(@Param("postingIds") Collection<Long> postingIds);

    /** 공고에 내가 가장 최근에 낸 지원. 거절·철회 뒤 다시 지원하면 새 지원이 나온다. */
    Optional<RecruitmentApplication> findFirstByPostingIdAndApplicantIdOrderByCreatedAtDescIdDesc(
            Long postingId, Long applicantId);

    /** 공고에 온 지원을 최신순으로 커서 다음부터 읽는다. */
    @Query("select a from RecruitmentApplication a where a.postingId = :postingId "
            + "and a.createdAt <= :#{#cursor.at()} "
            + "and (a.createdAt < :#{#cursor.at()} or a.id < :#{#cursor.id()}) "
            + "order by a.createdAt desc, a.id desc")
    List<RecruitmentApplication> findByPosting(@Param("postingId") Long postingId,
            @Param("cursor") TimeCursor cursor, Limit limit);

    /** 회원이 낸 지원을 최신순으로 커서 다음부터 읽는다. */
    @Query("select a from RecruitmentApplication a where a.applicantId = :applicantId "
            + "and a.createdAt <= :#{#cursor.at()} "
            + "and (a.createdAt < :#{#cursor.at()} or a.id < :#{#cursor.id()}) "
            + "order by a.createdAt desc, a.id desc")
    List<RecruitmentApplication> findByApplicant(@Param("applicantId") Long applicantId,
            @Param("cursor") TimeCursor cursor, Limit limit);
}
