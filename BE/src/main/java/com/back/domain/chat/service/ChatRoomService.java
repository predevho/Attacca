package com.back.domain.chat.service;

import com.back.domain.chat.dto.response.ChatRoomResponse;
import com.back.domain.chat.dto.response.ChatRoomSummaryResponse;
import com.back.domain.chat.dto.request.CreateRoomRequest;
import com.back.domain.chat.dto.request.InviteRequest;
import com.back.domain.chat.entity.ChatParticipant;
import com.back.domain.chat.entity.ChatRoom;
import com.back.domain.chat.entity.RoomType;
import com.back.domain.chat.repository.ChatParticipantRepository;
import com.back.domain.chat.repository.ChatRoomRepository;
import com.back.global.common.CursorPage;
import com.back.global.common.TimeCursor;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 채팅방 생성/상세/초대/퇴장. 1:1을 열고 요청을 처리하는 일은 {@link DirectRoomService}가 한다. */
@Service
@RequiredArgsConstructor
public class ChatRoomService {

    private final ChatRoomRepository roomRepository;
    private final ChatParticipantRepository participantRepository;
    private final DirectRoomService directRoomService;
    private final GroupInvitationService invitations;
    private final ChatRoomViews views;

    @Transactional
    public ChatRoomResponse createRoom(Long memberId, CreateRoomRequest request) {
        ChatRoom room = request.type() == RoomType.DIRECT
                ? createDirect(memberId, request.participantIdsOrEmpty())
                : createGroup(memberId, request);
        return views.detail(memberId, room);
    }

    private ChatRoom createDirect(Long memberId, List<Long> participantIds) {
        if (participantIds.size() != 1) {
            throw new BusinessException(ErrorCode.CHAT_INVALID_PARTICIPANTS);
        }
        return directRoomService.open(memberId, participantIds.getFirst());
    }

    private ChatRoom createGroup(Long memberId, CreateRoomRequest request) {
        List<Long> invitees = request.participantIdsOrEmpty();
        invitations.lockMembers(memberId, invitees);
        ChatRoom room = roomRepository.save(ChatRoom.createGroup(memberId, request.title()));
        participantRepository.save(ChatParticipant.join(room.getId(), memberId));
        invitations.invite(room.getId(), memberId, invitees);
        return room;
    }

    @Transactional(readOnly = true)
    public ChatRoomResponse getRoom(Long memberId, Long roomId) {
        ChatRoom room = findRoom(roomId);
        assertActiveParticipant(roomId, memberId);
        return views.detail(memberId, room);
    }

    @Transactional
    public ChatRoomResponse invite(Long memberId, Long roomId, InviteRequest request) {
        invitations.lockMembers(memberId, request.memberIds());
        ChatRoom room = lockRoom(roomId);
        assertActiveParticipant(roomId, memberId);
        if (room.getType() == RoomType.DIRECT) {
            throw new BusinessException(ErrorCode.CHAT_INVALID_PARTICIPANTS); // 1:1 에 초대 불가
        }
        invitations.invite(roomId, memberId, request.memberIds());
        return views.detail(memberId, room);
    }

    @Transactional
    public void leave(Long memberId, Long roomId) {
        ChatRoom room = lockRoom(roomId);
        room.declineBy(memberId); // 요청받은 사람이 답하지 않고 나가면 거절이다
        invitations.withdrawAllBy(memberId, roomId);
        participantRepository.findByRoomIdAndMemberId(roomId, memberId)
                .filter(ChatParticipant::isActive)
                .ifPresent(ChatParticipant::leave);
    }

    /** 활성 참여자가 아니면 403. WebSocket 인가·다른 서비스에서도 재사용. */
    public void assertActiveParticipant(Long roomId, Long memberId) {
        if (!participantRepository.existsByRoomIdAndMemberIdAndLeftAtIsNull(roomId, memberId)) {
            throw new BusinessException(ErrorCode.NOT_ROOM_PARTICIPANT);
        }
    }

    private ChatRoom lockRoom(Long roomId) {
        return roomRepository.findByIdForUpdate(roomId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CHAT_ROOM_NOT_FOUND));
    }

    private ChatRoom findRoom(Long roomId) {
        return roomRepository.findById(roomId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CHAT_ROOM_NOT_FOUND));
    }

    /**
     * 방 목록. 여러 번 나눠 읽는 동안 같은 시점을 본다. 그러지 않으면 읽는 사이 방에서 나간 사람에게
     * 나간 뒤의 메시지가 보일 수 있다.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CursorPage<ChatRoomSummaryResponse, TimeCursor> listRooms(Long memberId, TimeCursor cursor, int size) {
        List<ChatRoom> rows = roomRepository.findRoomsForMember(memberId, TimeCursor.orLatest(cursor), Limit.of(size + 1));
        return CursorPage.of(rows, size, room -> new TimeCursor(room.getLastMessageAt(), room.getId()),
                page -> views.summaries(memberId, page));
    }

    @Transactional
    public void markRead(Long memberId, Long roomId, Long lastReadMessageId) {
        findRoom(roomId);
        assertActiveParticipant(roomId, memberId);
        participantRepository.advanceLastRead(roomId, memberId, lastReadMessageId);
    }
}
