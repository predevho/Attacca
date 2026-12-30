package com.back.domain.chat.repository;

import com.back.domain.chat.entity.ChatInvitation;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatInvitationRepository extends JpaRepository<ChatInvitation, Long> {

    /**
     * 기다리는 초대가 있으면 그대로 둔다. 거절한 회원에게는 초대가 다시 가지 않지만, 앞의 초대가 보이지 않게 된
     * 뒤라면 새로 초대한 것처럼 방에 보이게 한다. 그러지 않으면 보이지 않는 것으로 거절했음을 알 수 있다.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = "insert into chat_invitation (room_id, member_id, inviter_id, status, created_at) "
            + "values (:roomId, :memberId, :inviterId, 'PENDING', :now) on conflict (room_id, member_id) do update "
            + "set inviter_id = excluded.inviter_id, created_at = excluded.created_at "
            + "where chat_invitation.inviter_id is null", nativeQuery = true)
    void inviteIfAbsent(@Param("roomId") Long roomId, @Param("memberId") Long memberId,
            @Param("inviterId") Long inviterId, @Param("now") LocalDateTime now);

    /**
     * 화면에서 본 바로 그 초대를 보낸 회원. 그사이 거두고 다른 사람이 새로 초대했으면 번호가 다르다.
     * 잠그기 전에 읽으므로 엔티티로 읽지 않는다.
     */
    @Query("select i.inviterId from ChatInvitation i where i.id = :id and i.roomId = :roomId "
            + "and i.memberId = :memberId and i.status = com.back.domain.chat.entity.InvitationStatus.PENDING")
    Optional<Long> findPendingInviter(@Param("id") Long id, @Param("roomId") Long roomId,
            @Param("memberId") Long memberId);

    /** 답하지 않은 초대가 아직 있을 때만 지운다. 겹친 수락과 거절 가운데 하나만 이긴다. */
    @Modifying
    @Query("delete from ChatInvitation i where i.id = :id "
            + "and i.status = com.back.domain.chat.entity.InvitationStatus.PENDING")
    int takePending(@Param("id") Long id);

    @Modifying
    @Query("delete from ChatInvitation i where i.roomId = :roomId and i.memberId = :memberId")
    void deleteOf(@Param("roomId") Long roomId, @Param("memberId") Long memberId);

    @Modifying
    @Query("update ChatInvitation i set i.status = com.back.domain.chat.entity.InvitationStatus.DECLINED "
            + "where i.id = :id and i.roomId = :roomId and i.memberId = :memberId")
    void decline(@Param("id") Long id, @Param("roomId") Long roomId, @Param("memberId") Long memberId);

    /** 두 회원 사이의 초대를 모두 거절된 것으로 바꾼다. */
    @Modifying
    @Query("update ChatInvitation i set i.status = com.back.domain.chat.entity.InvitationStatus.DECLINED "
            + "where (i.memberId = :memberId and i.inviterId = :otherId) "
            + "or (i.memberId = :otherId and i.inviterId = :memberId)")
    void declineBetween(@Param("memberId") Long memberId, @Param("otherId") Long otherId);

    /** 이 방에 보낸, 답하지 않은 초대를 거둔다. 거절한 초대는 {@link #hideDeclinedBy}로 함께 감춘다. */
    @Modifying
    @Query("delete from ChatInvitation i where i.roomId = :roomId and i.inviterId = :inviterId "
            + "and i.status = com.back.domain.chat.entity.InvitationStatus.PENDING")
    void withdrawPendingBy(@Param("roomId") Long roomId, @Param("inviterId") Long inviterId);

    /** 거절했다는 기록은 두고 방에서 보이지 않게 한다. 돌아와도 다시 보이지 않는다. */
    @Modifying
    @Query("update ChatInvitation i set i.inviterId = null where i.roomId = :roomId and i.inviterId = :inviterId")
    void hideDeclinedBy(@Param("roomId") Long roomId, @Param("inviterId") Long inviterId);

    /** 회원이 받은 초대와, 보냈지만 답하지 않은 초대를 지운다. */
    @Modifying
    @Query("delete from ChatInvitation i where i.memberId = :memberId or (i.inviterId = :memberId "
            + "and i.status = com.back.domain.chat.entity.InvitationStatus.PENDING)")
    void deleteAllOf(@Param("memberId") Long memberId);

    @Modifying
    @Query("update ChatInvitation i set i.inviterId = null where i.inviterId = :inviterId")
    void hideAllDeclinedBy(@Param("inviterId") Long inviterId);

    @Query("select i from ChatInvitation i where i.memberId = :memberId and i.inviterId not in :hidden "
            + "and i.status = com.back.domain.chat.entity.InvitationStatus.PENDING "
            + "and i.id < :cursor order by i.id desc")
    List<ChatInvitation> findPending(@Param("memberId") Long memberId, @Param("hidden") Collection<Long> hidden,
            @Param("cursor") Long cursor, Limit limit);

    /** {@link #findPending}과 같은 조건의 수. */
    @Query("select count(i) from ChatInvitation i where i.memberId = :memberId and i.inviterId not in :hidden "
            + "and i.status = com.back.domain.chat.entity.InvitationStatus.PENDING")
    long countPending(@Param("memberId") Long memberId, @Param("hidden") Collection<Long> hidden);

    /** 방에 있는 사람에게 보일, 초대했지만 참여하지 않은 회원. 거절한 회원도 함께 준다. 빼면 거절한 것이 드러난다. */
    @Query("select i.memberId from ChatInvitation i where i.roomId = :roomId and i.inviterId is not null "
            + "order by i.createdAt, i.memberId")
    List<Long> findInvitedMemberIds(@Param("roomId") Long roomId);
}
