package com.back.domain.report.repository;

import com.back.domain.report.entity.ReportDecision;
import com.back.domain.report.entity.ReportTargetType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReportDecisionRepository extends JpaRepository<ReportDecision, Long> {

    List<ReportDecision> findByTargetTypeAndTargetIdOrderByIdDesc(ReportTargetType targetType, Long targetId,
            Limit limit);

    @Query("select max(d.id) from ReportDecision d where d.targetType = :type and d.targetId = :targetId")
    Optional<Long> findLastId(@Param("type") ReportTargetType type, @Param("targetId") Long targetId);

    /** 지금 숨겨져 있는 {@code hiddenIds}를 숨긴 처리를 최근 것부터 읽는다. 다시 숨긴 것은 마지막 것만 읽는다. */
    @Query("""
            select d from ReportDecision d
            where d.targetType = :type and d.targetId in :hiddenIds and d.id < :before
              and d.action = com.back.domain.report.entity.DecisionAction.HIDE
              and not exists (select 1 from ReportDecision r where r.targetType = d.targetType
                  and r.targetId = d.targetId and r.id > d.id
                  and r.action = com.back.domain.report.entity.DecisionAction.RESTORE)
            order by d.id desc""")
    List<ReportDecision> findHiding(@Param("type") ReportTargetType type, @Param("hiddenIds") Collection<Long> hiddenIds,
            @Param("before") Long before, Limit limit);
}
