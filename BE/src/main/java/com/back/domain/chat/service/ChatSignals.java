package com.back.domain.chat.service;

import com.back.domain.block.service.BlockQueryService;
import com.back.domain.chat.entity.ChatRoom;
import com.back.domain.chat.entity.RequestStatus;
import com.back.domain.chat.repository.ChatRoomRepository;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 접속 상태와 입력 중을 이 방에 알려도 되는가. 수락하지 않은 1:1과 차단이 있는 1:1에는 알리지 않는다.
 * 알리면 방을 만들기만 해도 상대가 접속했는지 알 수 있다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ChatSignals {

    private final ChatRoomRepository roomRepository;
    private final BlockQueryService blockQueryService;

    public boolean isAllowed(ChatRoom room, Long memberId) {
        return !room.isDirect() || (room.getRequestStatus() == RequestStatus.OPEN
                && !blockQueryService.isBlockedBetween(memberId, room.otherOf(memberId)));
    }

    public boolean isAllowed(Long roomId, Long memberId) {
        return roomRepository.findById(roomId).filter(room -> isAllowed(room, memberId)).isPresent();
    }

    /** 이 회원이 참여 중이고 신호를 알려도 되는 방들. */
    public List<Long> roomIdsOf(Long memberId) {
        Set<Long> blocked = blockQueryService.findBlockedWith(memberId);
        return roomRepository.findOpenRooms(memberId).stream()
                .filter(room -> !room.isDirect() || !blocked.contains(room.otherOf(memberId)))
                .map(ChatRoom::getId).toList();
    }
}
