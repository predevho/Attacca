package com.back.domain.chat.dto.response;

import com.back.domain.chat.dto.ChatPhase;
import com.back.domain.chat.entity.RoomType;
import com.back.domain.member.dto.MemberDisplay;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 방 목록 항목. displayName 은 DIRECT=상대 닉네임 / GROUP=title(없으면 null, 화면이 참여자 이름으로 만든다).
 *
 * @param members 나를 뺀 참여자를 먼저 들어온 순서로 최대 4명
 * @param participantCount 나를 포함한 전체 인원
 */
public record ChatRoomSummaryResponse(Long id, RoomType type, String displayName,
        List<MemberDisplay> members, long participantCount,
        LastMessage lastMessage, long unreadCount, LocalDateTime lastMessageAt, ChatPhase phase) {

    /** senderNickname 은 방을 나간 사람이어도 채운다. */
    public record LastMessage(String content, Long senderId, String senderNickname, LocalDateTime createdAt) {
    }
}
