package com.back.domain.chat.repository;

import com.back.domain.chat.entity.ChatRoom;
import com.back.global.common.TimeCursor;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {

    /**
     * 방 행을 커밋할 때까지 잠그고 읽는다. 전송, 초대, 퇴장은 모두 이것으로 시작해 한 방에서 차례로 처리된다.
     * 회원 행도 잠가야 하면 회원을 먼저 잠근다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ChatRoom r where r.id = :id")
    Optional<ChatRoom> findByIdForUpdate(@Param("id") Long id);

    /** 1:1 방을 잠그고 읽는다. 두 회원을 먼저 잠근 뒤에 부른다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ChatRoom r where r.directKey = :directKey")
    Optional<ChatRoom> findByDirectKeyForUpdate(@Param("directKey") String directKey);

    /** 방을 읽지 않고 1:1의 짝만 알아낸다. 단체방이거나 없는 방이면 비어 있다. */
    @Query("select r.directKey from ChatRoom r where r.id = :id and r.directKey is not null")
    Optional<String> findDirectKey(@Param("id") Long id);

    /** 수락해 자유롭게 주고받는 1:1이 있는가. */
    @Query("select count(r) > 0 from ChatRoom r where r.directKey = :directKey "
            + "and r.requestStatus = com.back.domain.chat.entity.RequestStatus.OPEN")
    boolean existsOpenDirect(@Param("directKey") String directKey);

    /** 수락하지 않은 1:1을 뺀, 회원이 참여 중인 방. */
    @Query("select r from ChatRoom r where r.requestStatus = com.back.domain.chat.entity.RequestStatus.OPEN "
            + "and r.id in (select p.roomId from ChatParticipant p where p.memberId = :memberId and p.leftAt is null)")
    List<ChatRoom> findOpenRooms(@Param("memberId") Long memberId);

    /** 회원이 받아 아직 답하지 않은 요청을 최신순으로 커서 다음부터. {@code hidden}이 보낸 것은 뺀다. */
    @Query("select r from ChatRoom r where r.requestTo = :memberId "
            + "and r.requestStatus = com.back.domain.chat.entity.RequestStatus.PENDING "
            + "and exists (select 1 from ChatParticipant p where p.roomId = r.id and p.memberId <> :memberId "
            + "  and p.memberId not in :hidden) "
            + "and r.lastMessageAt <= :#{#cursor.at()} "
            + "and (r.lastMessageAt < :#{#cursor.at()} or r.id < :#{#cursor.id()}) "
            + "order by r.lastMessageAt desc, r.id desc")
    List<ChatRoom> findRequests(@Param("memberId") Long memberId, @Param("hidden") Collection<Long> hidden,
            @Param("cursor") TimeCursor cursor, Limit limit);

    /** {@link #findRequests}와 같은 조건의 수. */
    @Query("select count(r) from ChatRoom r where r.requestTo = :memberId "
            + "and r.requestStatus = com.back.domain.chat.entity.RequestStatus.PENDING "
            + "and exists (select 1 from ChatParticipant p where p.roomId = r.id and p.memberId <> :memberId "
            + "  and p.memberId not in :hidden)")
    long countRequests(@Param("memberId") Long memberId, @Param("hidden") Collection<Long> hidden);

    /** 회원이 주고받은, 답을 기다리는 요청을 모두 닫는다. 여러 탈퇴가 겹쳐도 멈추지 않게 번호 순서로 잠근다. */
    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query(value = "update chat_room set request_status = 'DECLINED' where id in (select r.id from chat_room r "
            + "where r.request_status = 'PENDING' and r.id in (select p.room_id from chat_participant p "
            + "where p.member_id = :memberId) order by r.id for update)", nativeQuery = true)
    void declineAllOf(@Param("memberId") Long memberId);

    /**
     * 회원의 대화 목록. 마지막 메시지 최신순으로 커서 다음부터. 메시지가 없는 1:1은 누구에게도 보이지 않고,
     * 받은 요청은 요청함에만, 거절한 요청은 어디에도 보이지 않는다.
     */
    @Query("select r from ChatRoom r "
            + "where r.id in (select p.roomId from ChatParticipant p "
            + "  where p.memberId = :memberId and p.leftAt is null) "
            + "and r.requestStatus <> com.back.domain.chat.entity.RequestStatus.NEW "
            + "and (r.requestTo is null or r.requestTo <> :memberId) "
            + "and r.lastMessageAt <= :#{#cursor.at()} "
            + "and (r.lastMessageAt < :#{#cursor.at()} or r.id < :#{#cursor.id()}) "
            + "order by r.lastMessageAt desc, r.id desc")
    List<ChatRoom> findRoomsForMember(@Param("memberId") Long memberId, @Param("cursor") TimeCursor cursor, Limit limit);
}
