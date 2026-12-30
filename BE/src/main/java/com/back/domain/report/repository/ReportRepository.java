package com.back.domain.report.repository;

import com.back.domain.report.dto.OpenReports;
import com.back.domain.report.entity.Report;
import com.back.domain.report.entity.ReportTargetType;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReportRepository extends JpaRepository<Report, Long> {

    boolean existsByReporterIdAndTargetTypeAndTargetId(Long reporterId, ReportTargetType targetType, Long targetId);

    /** 처리할 대상을 첫 신고가 온 순서로 읽는다. 새 신고가 와도 순서가 바뀌지 않는다. */
    @Query("""
            select new com.back.domain.report.dto.OpenReports(r.targetType, r.targetId, min(r.id), count(r), min(r.createdAt))
            from Report r where r.decisionId is null
            group by r.targetType, r.targetId having min(r.id) > :after order by min(r.id)""")
    List<OpenReports> findOpenCases(@Param("after") Long after, Limit limit);

    @Query(value = "select count(*) from (select 1 from report where decision_id is null group by target_type, target_id) c",
            nativeQuery = true)
    long countOpenCases();

    long countByTargetTypeAndTargetIdAndDecisionIdIsNull(ReportTargetType targetType, Long targetId);

    List<Report> findByTargetTypeAndTargetIdAndDecisionIdIsNullOrderById(ReportTargetType targetType, Long targetId,
            Limit limit);

    @Query("select r.id from Report r where r.targetType = :type and r.targetId = :targetId and r.decisionId is null "
            + "order by r.id")
    List<Long> findOpenIds(@Param("type") ReportTargetType type, @Param("targetId") Long targetId, Limit limit);

    /** 관리자가 본 신고까지만 닫고, 닫은 수를 돌려준다. */
    @Modifying
    @Query("update Report r set r.decisionId = :decisionId where r.targetType = :type and r.targetId = :targetId "
            + "and r.decisionId is null and r.id <= :upToId")
    int close(@Param("type") ReportTargetType type, @Param("targetId") Long targetId, @Param("upToId") Long upToId,
            @Param("decisionId") Long decisionId);

    /** 탈퇴한 회원이 쓴 설명을 지운다. 신고가 있었다는 사실은 남긴다. */
    @Modifying
    @Query("update Report r set r.description = null where r.reporterId = :reporterId")
    void eraseDescriptions(@Param("reporterId") Long reporterId);
}
