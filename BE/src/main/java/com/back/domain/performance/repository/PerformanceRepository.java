package com.back.domain.performance.repository;

import com.back.domain.performance.entity.Performance;
import com.back.domain.report.dto.ReportedContent;
import com.back.global.common.TimeCursor;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PerformanceRepository extends JpaRepository<Performance, Long> {

    Optional<Performance> findByIdAndDeletedAtIsNull(Long id);

    /** 고치기 전에 잠근다. 잠그지 않으면 동시에 저장한 수정이 취소나 삭제를 되돌린다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Performance p where p.id = :id and p.deletedAt is null")
    Optional<Performance> findActiveByIdForUpdate(@Param("id") Long id);

    /** 지운 공연도 잠근다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Performance p where p.id = :id")
    Optional<Performance> findByIdForUpdate(@Param("id") Long id);

    /** 엔티티로 읽지 않는다. 먼저 읽으면 잠근 뒤에도 옛 상태가 나온다. */
    @Query("select new com.back.domain.report.dto.ReportedContent(p.id, p.organizerId, p.title, p.contentVersion, "
            + "p.hiddenAt is not null, p.deletedAt is not null) from Performance p where p.id in :ids")
    List<ReportedContent> findContents(@Param("ids") Collection<Long> ids);

    @Query("select p.id from Performance p where p.hiddenAt is not null and p.deletedAt is null")
    Set<Long> findHiddenIds();

    /** 열릴 공연을 이른 순으로 커서 다음부터 {@code until} 전까지 읽는다. */
    default List<Performance> findAfter(TimeCursor cursor, LocalDateTime until, Limit limit) {
        return findAfter(cursor.at(), cursor.id(), until, limit);
    }

    @Query("""
            select p from Performance p
            where p.deletedAt is null and p.canceledAt is null and p.hiddenAt is null
              and p.performedAt >= :at and (p.performedAt > :at or p.id > :id)
              and p.performedAt < :until
            order by p.performedAt, p.id""")
    List<Performance> findAfter(@Param("at") LocalDateTime at, @Param("id") Long id,
            @Param("until") LocalDateTime until, Limit limit);

    /** 열린 공연을 늦은 순으로 커서 다음부터 읽는다. */
    default List<Performance> findBefore(TimeCursor cursor, Limit limit) {
        return findBefore(cursor.at(), cursor.id(), limit);
    }

    @Query("""
            select p from Performance p
            where p.deletedAt is null and p.canceledAt is null and p.hiddenAt is null
              and p.performedAt <= :at and (p.performedAt < :at or p.id < :id)
            order by p.performedAt desc, p.id desc""")
    List<Performance> findBefore(@Param("at") LocalDateTime at, @Param("id") Long id, Limit limit);
}
