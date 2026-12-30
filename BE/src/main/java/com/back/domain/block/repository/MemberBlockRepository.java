package com.back.domain.block.repository;

import com.back.domain.block.entity.MemberBlock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberBlockRepository extends JpaRepository<MemberBlock, Long> {

    boolean existsByBlockerIdAndBlockedId(Long blockerId, Long blockedId);

    /** {@code memberId}와 {@code others} 가운데 누구든 한쪽이라도 차단했는가. */
    @Query("select count(b) > 0 from MemberBlock b where (b.blockerId = :memberId and b.blockedId in :others) "
            + "or (b.blockedId = :memberId and b.blockerId in :others)")
    boolean existsBetween(@Param("memberId") Long memberId, @Param("others") Collection<Long> others);

    /** 이 회원이 차단했거나 이 회원을 차단한 회원들. */
    @Query("select case when b.blockerId = :memberId then b.blockedId else b.blockerId end from MemberBlock b "
            + "where b.blockerId = :memberId or b.blockedId = :memberId")
    Set<Long> findBlockedWith(@Param("memberId") Long memberId);

    /** 이미 있으면 아무 일도 하지 않는다. */
    @Modifying
    @Query(value = "insert into member_block (blocker_id, blocked_id, created_at) values (:blockerId, :blockedId, :now) "
            + "on conflict (blocker_id, blocked_id) do nothing", nativeQuery = true)
    void insertIfAbsent(@Param("blockerId") Long blockerId, @Param("blockedId") Long blockedId,
            @Param("now") LocalDateTime now);

    /** 없으면 아무 일도 하지 않는다. */
    @Modifying
    @Query("delete from MemberBlock b where b.blockerId = :blockerId and b.blockedId = :blockedId")
    void deletePair(@Param("blockerId") Long blockerId, @Param("blockedId") Long blockedId);

    /** 한 회원이 한 차단과 받은 차단을 모두 지운다. 두 회원의 탈퇴가 겹쳐도 멈추지 않게 번호 순서로 잠근다. */
    @Modifying
    @Query(value = "delete from member_block where id in (select id from member_block "
            + "where blocker_id = :memberId or blocked_id = :memberId order by id for update)", nativeQuery = true)
    void deleteAllOf(@Param("memberId") Long memberId);

    /** 최근에 차단한 순서. */
    @Query("select b from MemberBlock b where b.blockerId = :blockerId and (:cursor is null or b.id < :cursor) "
            + "order by b.id desc")
    List<MemberBlock> findBlocks(@Param("blockerId") Long blockerId, @Param("cursor") Long cursor, Limit limit);
}
