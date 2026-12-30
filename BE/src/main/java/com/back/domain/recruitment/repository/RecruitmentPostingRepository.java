package com.back.domain.recruitment.repository;

import com.back.domain.member.entity.Instrument;
import com.back.domain.recruitment.entity.RecruitmentPosting;
import com.back.domain.recruitment.dto.RecruitmentScope;
import com.back.domain.recruitment.dto.RecruitmentSearch;
import com.back.domain.recruitment.entity.PayType;
import com.back.global.common.TimeCursor;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecruitmentPostingRepository extends JpaRepository<RecruitmentPosting, Long> {

    Optional<RecruitmentPosting> findByIdAndDeletedAtIsNull(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from RecruitmentPosting p where p.id = :id and p.deletedAt is null")
    Optional<RecruitmentPosting> findActiveByIdForUpdate(@Param("id") Long id);

    /** 삭제된 공고도 잠근다. 지원자는 공고가 지워진 뒤에도 자기 지원을 거둘 수 있다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from RecruitmentPosting p where p.id = :id")
    Optional<RecruitmentPosting> findByIdForUpdate(@Param("id") Long id);

    @Query("select p.authorId from RecruitmentPosting p where p.id = :id and p.deletedAt is null")
    Optional<Long> findAuthorId(@Param("id") Long id);

    /** 삭제된 공고의 작성자도 찾는다. */
    @Query("select p.authorId from RecruitmentPosting p where p.id = :id")
    Optional<Long> findAuthorIdEvenIfDeleted(@Param("id") Long id);

    /** 작성자의 모집 중인 공고를 모두 잠근다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from RecruitmentPosting p where p.authorId = :authorId and p.deletedAt is null "
            + "and p.status = com.back.domain.recruitment.entity.RecruitmentStatus.OPEN order by p.id")
    List<RecruitmentPosting> findOpenByAuthorForUpdate(@Param("authorId") Long authorId);

    /**
     * 지우지 않은 공고를 조건으로 걸러 최신순으로 커서 다음부터 읽는다. 마감 시각이 지난 공고는 상태가 OPEN이어도
     * 마감이다.
     *
     * @param hiddenAuthors 이 작성자들의 공고는 뺀다
     */
    default List<RecruitmentPosting> search(RecruitmentSearch search, Collection<String> regions,
            Collection<Long> hiddenAuthors, LocalDateTime now, TimeCursor cursor, Limit limit) {
        return search(search.scope() == RecruitmentScope.OPEN, search.scope() == RecruitmentScope.CLOSED, now,
                search.instrument(), search.payType(), regions == null, regions == null ? List.of() : regions,
                hiddenAuthors, cursor.at(), cursor.id(), limit);
    }

    @Query("""
            select p from RecruitmentPosting p
            where p.deletedAt is null
              and p.createdAt <= :before and (p.createdAt < :before or p.id < :beforeId)
              and p.authorId not in :hiddenAuthors
              and (:onlyOpen = false
                   or (p.status = com.back.domain.recruitment.entity.RecruitmentStatus.OPEN
                       and (p.deadline is null or p.deadline > :now)))
              and (:onlyClosed = false
                   or p.status = com.back.domain.recruitment.entity.RecruitmentStatus.CLOSED
                   or p.deadline <= :now)
              and (:instrument is null or exists (
                   select 1 from RecruitmentPart r where r.posting = p and r.instrument = :instrument))
              and (:payType is null or p.payType = :payType)
              and (:anyRegion = true or p.regionCode in :regions)
            order by p.createdAt desc, p.id desc""")
    List<RecruitmentPosting> search(@Param("onlyOpen") boolean onlyOpen, @Param("onlyClosed") boolean onlyClosed,
            @Param("now") LocalDateTime now, @Param("instrument") Instrument instrument,
            @Param("payType") PayType payType, @Param("anyRegion") boolean anyRegion,
            @Param("regions") Collection<String> regions, @Param("hiddenAuthors") Collection<Long> hiddenAuthors,
            @Param("before") LocalDateTime before, @Param("beforeId") Long beforeId, Limit limit);
}
