package com.back.domain.chat.service;

import com.back.domain.block.service.BlockListener;
import com.back.domain.block.service.BlockQueryService;
import com.back.domain.chat.dto.response.ChatRoomSummaryResponse;
import com.back.domain.chat.entity.ChatParticipant;
import com.back.domain.chat.entity.ChatRoom;
import com.back.domain.chat.entity.RequestStatus;
import com.back.domain.chat.repository.ChatParticipantRepository;
import com.back.domain.chat.repository.ChatRoomRepository;
import com.back.domain.member.service.MemberLocks;
import com.back.domain.member.service.MemberQueryService;
import com.back.domain.recruitment.service.RecruitmentRelations;
import com.back.global.common.CursorPage;
import com.back.global.common.TimeCursor;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 1:1 방을 열고, 누가 누구에게 보낼 수 있는지 정한다. (DOMAIN-CHAT-STATUTE §4.3)
 *
 * <p>늘 두 회원(번호 순서), 방, 참여자 순서로 잠근다. 차단과 탈퇴 신청도 회원부터 잠그므로 차례로 처리된다.
 * 방 엔티티는 잠근 뒤에만 읽는다. 먼저 읽으면 잠그고 나서도 옛 상태가 남는다.
 */
@Service
@RequiredArgsConstructor
public class DirectRoomService implements BlockListener {

    private final ChatRoomRepository roomRepository;
    private final ChatParticipantRepository participantRepository;
    private final MemberLocks memberLocks;
    private final MemberQueryService memberQueryService;
    private final BlockQueryService blockQueryService;
    private final RecruitmentRelations recruitmentRelations;
    private final ChatRoomViews views;

    /**
     * 두 사람의 방을 연다. 이미 있으면 그 방이고, 내가 나갔던 방이면 다시 참여한다.
     * 보낼 수 없는 사이라도 있던 방은 읽을 수 있게 돌려준다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public ChatRoom open(Long memberId, Long otherId) {
        ChatRoom wanted = ChatRoom.createDirect(memberId, otherId);
        String key = wanted.getDirectKey();
        memberLocks.lockAll(Set.of(memberId, otherId));
        ChatRoom room = roomRepository.findByDirectKeyForUpdate(key).orElse(null);
        if (room != null) {
            rejoin(room, memberId);
            return room;
        }
        requireReachable(memberId, otherId);
        ChatRoom created = roomRepository.save(wanted);
        participantRepository.save(ChatParticipant.join(created.getId(), memberId));
        participantRepository.save(ChatParticipant.join(created.getId(), otherId));
        return created;
    }

    /** 방보다 먼저 두 회원을 잠근다. 단체방이거나 없는 방이면 아무 일도 하지 않는다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockMembersOf(Long roomId) {
        roomRepository.findDirectKey(roomId)
                .ifPresent(key -> memberLocks.lockAll(ChatRoom.membersOf(key)));
    }

    /**
     * 새 메시지를 보내도 되는지 보고, 방의 상태를 그에 맞게 바꾼다. 두 회원과 방을 잠근 뒤에 부른다.
     * 이미 저장된 메시지를 다시 보낸 것이면 부르지 않는다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void beforeNewMessage(ChatRoom room, Long senderId) {
        Long otherId = room.otherOf(senderId);
        requireReachable(senderId, otherId);
        switch (room.getRequestStatus()) {
            case OPEN -> { }
            case NEW -> {
                rejoin(room, otherId); // 비어 있던 방을 나갔더라도 받은 요청은 열 수 있어야 한다
                if (recruitmentRelations.areAuthorAndApplicant(senderId, otherId)) {
                    room.open();
                } else {
                    room.requestTo(otherId);
                }
            }
            case PENDING, DECLINED -> {
                if (room.isRequestedTo(senderId)) {
                    throw new BusinessException(ErrorCode.CHAT_REQUEST_NOT_ACCEPTED);
                }
                if (!recruitmentRelations.areAuthorAndApplicant(senderId, otherId)) {
                    throw new BusinessException(ErrorCode.CHAT_REQUEST_WAITING);
                }
                room.open();
            }
        }
        if (room.getRequestStatus() == RequestStatus.OPEN) {
            rejoin(room, otherId); // 나갔던 사람에게도 새 메시지는 온다
        }
    }

    /** 받은 요청을 수락한다. 거절했던 것도 받은 사람이 직접 고르면 수락할 수 있다. 이미 열린 방이면 그대로 둔다. */
    @Transactional
    public void accept(Long memberId, Long roomId) {
        lockMembersOf(roomId);
        ChatRoom room = lockDirect(memberId, roomId);
        if (room.getRequestStatus() == RequestStatus.OPEN) {
            return;
        }
        if (!room.isRequestedTo(memberId)) {
            throw new BusinessException(ErrorCode.CHAT_REQUEST_WAITING);
        }
        requireReachable(memberId, room.otherOf(memberId));
        room.open();
    }

    /** 거절한다. 보낸 사람에게는 알리지 않는다. 이미 수락했거나 거절했으면 바꾸지 않는다. */
    @Transactional
    public void decline(Long memberId, Long roomId) {
        lockDirect(memberId, roomId).declineBy(memberId);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CursorPage<ChatRoomSummaryResponse, TimeCursor> getRequests(Long memberId, TimeCursor cursor, int size) {
        List<ChatRoom> rows = roomRepository.findRequests(memberId, memberQueryService.findLeavingIds(),
                TimeCursor.orLatest(cursor), Limit.of(size + 1));
        return CursorPage.of(rows, size, room -> new TimeCursor(room.getLastMessageAt(), room.getId()),
                page -> views.summaries(memberId, page));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public long countRequests(Long memberId) {
        return roomRepository.countRequests(memberId, memberQueryService.findLeavingIds());
    }

    /** 기다리던 요청을 거절된 것으로 바꾼다. 차단을 풀어도 되살리지 않는다. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void onBlocked(Long blockerId, Long blockedId) {
        roomRepository.findByDirectKeyForUpdate(ChatRoom.directKey(blockerId, blockedId))
                .ifPresent(ChatRoom::decline);
    }

    /** 탈퇴가 확정된 회원이 주고받은 요청을 닫는다. 부르는 쪽이 그 회원을 잠그고 있어야 한다. */
    @Transactional
    public void eraseFor(Long memberId) {
        roomRepository.declineAllOf(memberId);
    }

    /** 차단했거나 활동하지 않는 상대에게는 보낼 수 없다. 어느 쪽인지 구분되지 않게 한 문구로 답한다. */
    private void requireReachable(Long memberId, Long otherId) {
        memberLocks.lockActive(memberId);
        if (!memberLocks.tryLockActive(otherId) || blockQueryService.isBlockedBetween(memberId, otherId)) {
            throw new BusinessException(ErrorCode.CHAT_NOT_ALLOWED);
        }
    }

    private ChatRoom lockDirect(Long memberId, Long roomId) {
        ChatRoom room = roomRepository.findByIdForUpdate(roomId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CHAT_ROOM_NOT_FOUND));
        if (!participantRepository.existsByRoomIdAndMemberIdAndLeftAtIsNull(roomId, memberId)) {
            throw new BusinessException(ErrorCode.NOT_ROOM_PARTICIPANT);
        }
        if (!room.isDirect()) {
            throw new BusinessException(ErrorCode.CHAT_INVALID_PARTICIPANTS);
        }
        return room;
    }

    private void rejoin(ChatRoom room, Long memberId) {
        participantRepository.findByRoomIdAndMemberId(room.getId(), memberId)
                .ifPresent(ChatParticipant::rejoin);
    }
}
