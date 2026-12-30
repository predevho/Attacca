package com.back.domain.chat.repository;

import com.back.domain.chat.entity.ChatParticipant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatParticipantRepository extends JpaRepository<ChatParticipant, Long> {

    Optional<ChatParticipant> findByRoomIdAndMemberId(Long roomId, Long memberId);

    boolean existsByRoomIdAndMemberIdAndLeftAtIsNull(Long roomId, Long memberId);

    /**
     * 지금 이 방의 메시지를 받아도 되는가. 방을 나갔거나, 탈퇴했거나, 탈퇴를 신청했으면 false다.
     * 받는 사람마다 한 번씩 부르므로 참여와 회원 상태를 한 번에 본다.
     */
    @Query("select count(p) > 0 from ChatParticipant p join Member m on m.id = p.memberId "
            + "where p.roomId = :roomId and p.memberId = :memberId and p.leftAt is null "
            + "and m.deletedAt is null and m.withdrawalRequestedAt is null")
    boolean canReceive(@Param("roomId") Long roomId, @Param("memberId") Long memberId);

    /**
     * 읽은 곳을 앞으로만 옮긴다. 행을 읽어 고치지 않고 조건을 붙여 바로 바꾼다. 읽어서 고치면 그 사이의
     * 퇴장을 되돌리거나, 다른 탭이 더 읽은 곳을 뒤로 돌릴 수 있다. 이 방의 메시지가 아니면 바꾸지 않는다.
     */
    @Modifying
    @Query("update ChatParticipant p set p.lastReadMessageId = :messageId "
            + "where p.roomId = :roomId and p.memberId = :memberId and p.leftAt is null "
            + "and (p.lastReadMessageId is null or p.lastReadMessageId < :messageId) "
            + "and exists (select 1 from ChatMessage m where m.id = :messageId and m.roomId = :roomId)")
    int advanceLastRead(@Param("roomId") Long roomId, @Param("memberId") Long memberId,
            @Param("messageId") Long messageId);

    List<ChatParticipant> findByRoomIdAndLeftAtIsNullOrderByIdAsc(Long roomId);

    /**
     * 방마다 나를 뺀 참여자를 먼저 들어온 순서로 {@code limit}명까지만 읽는다.
     * 큰 그룹의 참여자를 모두 읽어 오지 않도록 자르기와 세기를 DB에서 한다. 나만 남은 방은 결과에 없다.
     */
    @Query(value = "select t.room_id as roomId, t.member_id as memberId, t.other_count as otherCount from ("
            + "select p.room_id, p.member_id, p.id, "
            + "row_number() over (partition by p.room_id order by p.id) as position_no, "
            + "count(*) over (partition by p.room_id) as other_count "
            + "from chat_participant p "
            + "where p.room_id in (:roomIds) and p.left_at is null and p.member_id <> :viewerId"
            + ") t where t.position_no <= :limit order by t.room_id, t.id", nativeQuery = true)
    List<RoomMemberPreview> findPreviews(@Param("roomIds") Collection<Long> roomIds,
            @Param("viewerId") Long viewerId, @Param("limit") int limit);
}
