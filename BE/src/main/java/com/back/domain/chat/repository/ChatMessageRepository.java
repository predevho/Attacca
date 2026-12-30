package com.back.domain.chat.repository;

import com.back.domain.chat.entity.ChatMessage;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    /** 방 메시지 이력: cursor 미만을 id 내림차순(최신→과거). cursor=null 이면 최신부터. */
    @Query("select m from ChatMessage m "
            + "where m.roomId = :roomId and (:cursor is null or m.id < :cursor) "
            + "order by m.id desc")
    List<ChatMessage> findHistory(@Param("roomId") Long roomId, @Param("cursor") Long cursor,
            Pageable pageable);

    /** {@code after} 다음 메시지를 오래된 것부터. 끊긴 동안의 메시지를 채울 때 쓴다. */
    @Query("select m from ChatMessage m where m.roomId = :roomId and m.id > :after order by m.id")
    List<ChatMessage> findAfter(@Param("roomId") Long roomId, @Param("after") Long after, Pageable pageable);

    /**
     * 같은 사람이 같은 번호로 보낸 적이 없을 때만 저장한다. JPA를 거치지 않으므로 시각을 직접 넣는다.
     *
     * @return 저장했으면 1, 이미 있으면 0
     */
    @Modifying
    @Query(value = "insert into chat_message (room_id, sender_id, client_message_id, content, created_at, updated_at) "
            + "values (:roomId, :senderId, :clientMessageId, :content, :now, :now) "
            + "on conflict (sender_id, client_message_id) where client_message_id is not null do nothing",
            nativeQuery = true)
    int insertIfAbsent(@Param("roomId") Long roomId, @Param("senderId") Long senderId,
            @Param("clientMessageId") UUID clientMessageId, @Param("content") String content,
            @Param("now") LocalDateTime now);

    boolean existsBySenderIdAndClientMessageId(Long senderId, UUID clientMessageId);

    Optional<ChatMessage> findBySenderIdAndClientMessageId(Long senderId, UUID clientMessageId);

    /** 각 방의 마지막 메시지 1개씩(방 목록 미리보기). 방당 max(id) 를 한 번에. */
    @Query("select m from ChatMessage m where m.id in "
            + "(select max(m2.id) from ChatMessage m2 where m2.roomId in :roomIds group by m2.roomId)")
    List<ChatMessage> findLatestPerRoom(@Param("roomIds") List<Long> roomIds);

    /**
     * 방별 안 읽은 수: 내 읽음커서 이후의 '상대' 메시지 수를 한 번에 집계.
     *
     * <p>불변식: 호출측은 반드시 memberId가 활성 참여 중인 roomIds만 전달해야 한다
     * (LEFT JOIN 특성상 비참여 방은 전부 안읽음으로 집계됨). listRooms가 findRoomsForMember로
     * 이 불변식을 보장한다.
     */
    @Query("select m.roomId as roomId, count(m) as unreadCount from ChatMessage m "
            + "left join ChatParticipant p on p.roomId = m.roomId and p.memberId = :memberId "
            + "where m.roomId in :roomIds and m.senderId <> :memberId "
            + "  and (p.lastReadMessageId is null or m.id > p.lastReadMessageId) "
            + "group by m.roomId")
    List<RoomUnreadCount> countUnreadPerRoom(@Param("memberId") Long memberId,
            @Param("roomIds") List<Long> roomIds);
}
