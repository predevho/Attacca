package com.back.domain.chat.service;

import com.back.domain.block.service.BlockQueryService;
import com.back.domain.chat.dto.ChatPhase;
import com.back.domain.chat.dto.ParticipantView;
import com.back.domain.chat.dto.response.ChatInvitationResponse;
import com.back.domain.chat.dto.response.ChatRoomResponse;
import com.back.domain.chat.dto.response.ChatRoomSummaryResponse;
import com.back.domain.chat.dto.response.ChatRoomSummaryResponse.LastMessage;
import com.back.domain.chat.entity.ChatInvitation;
import com.back.domain.chat.entity.ChatMessage;
import com.back.domain.chat.entity.ChatParticipant;
import com.back.domain.chat.entity.ChatRoom;
import com.back.domain.chat.repository.ChatInvitationRepository;
import com.back.domain.chat.repository.ChatMessageRepository;
import com.back.domain.chat.repository.ChatParticipantRepository;
import com.back.domain.chat.repository.ChatRoomRepository;
import com.back.domain.chat.repository.RoomMemberPreview;
import com.back.domain.chat.repository.RoomUnreadCount;
import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.member.service.MemberQueryService;
import com.back.domain.recruitment.service.RecruitmentRelations;
import com.back.global.websocket.PresenceRegistry;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 방을 응답으로 바꾼다. 보는 사람에 따라 다르게 보인다.
 *
 * <p>1:1의 상대는 참여자 행이 아니라 방의 짝에서 찾는다. 상대가 나갔다고 이름이 사라지면 거절하거나 나간 것이 드러난다.
 */
@Component
@RequiredArgsConstructor
class ChatRoomViews {

    /** 방 목록의 얼굴과 이름에 쓰는 참여자 수. */
    private static final int MAX_PREVIEW_MEMBERS = 4;

    private final ChatParticipantRepository participantRepository;
    private final ChatMessageRepository messageRepository;
    private final ChatRoomRepository roomRepository;
    private final ChatInvitationRepository invitationRepository;
    private final MemberQueryService memberQueryService;
    private final PresenceRegistry presenceRegistry;
    private final BlockQueryService blockQueryService;
    private final ChatSignals signals;
    private final RecruitmentRelations recruitmentRelations;

    ChatRoomResponse detail(Long viewerId, ChatRoom room) {
        List<Long> ids = room.isDirect() ? List.of(viewerId, room.otherOf(viewerId))
                : participantRepository.findByRoomIdAndLeftAtIsNullOrderByIdAsc(room.getId()).stream()
                        .map(ChatParticipant::getMemberId).toList();
        List<Long> invited = room.isDirect() ? List.of() : invitationRepository.findInvitedMemberIds(room.getId());
        Set<Long> unique = Set.copyOf(ids);
        Set<Long> everyone = new HashSet<>(ids);
        everyone.addAll(invited);
        Map<Long, MemberDisplay> displays = memberQueryService.findDisplaysByIds(everyone);
        Set<Long> online = presenceRegistry.onlineAmong(
                signals.isAllowed(room, viewerId) ? unique : Set.of(viewerId)); // 나까지 감추면 차단당한 것을 알 수 있다
        List<ParticipantView> participants = ids.stream()
                .map(id -> toView(displays.get(id), id, online.contains(id))).toList();
        return new ChatRoomResponse(room.getId(), room.getType(), room.getTitle(), participants, room.getCreatedAt(),
                phaseOf(room, viewerId),
                room.isDirect() && blockQueryService.hasBlocked(viewerId, room.otherOf(viewerId)),
                invited.stream().map(displays::get).filter(Objects::nonNull).toList());
    }

    /** 요청을 기다리는 사이 모집으로 이어졌으면 더 보낼 수 있다. 방의 상태는 실제로 보낼 때 바꾼다. */
    private ChatPhase phaseOf(ChatRoom room, Long viewerId) {
        ChatPhase phase = ChatPhase.of(room, viewerId);
        return phase == ChatPhase.WAITING && recruitmentRelations.areAuthorAndApplicant(viewerId, room.otherOf(viewerId))
                ? ChatPhase.OPEN : phase;
    }

    private static ParticipantView toView(MemberDisplay display, Long memberId, boolean online) {
        return display == null ? new ParticipantView(memberId, null, false, online)
                : new ParticipantView(display.memberId(), display.nickname(), display.verified(), online);
    }

    /** 방이 늘어도 쿼리 수가 같다. 부르는 쪽이 같은 시점으로 읽는 트랜잭션을 열어 둔다. */
    List<ChatRoomSummaryResponse> summaries(Long viewerId, List<ChatRoom> rooms) {
        if (rooms.isEmpty()) {
            return List.of();
        }
        List<Long> roomIds = rooms.stream().map(ChatRoom::getId).toList();
        Map<Long, ChatMessage> lastMessages = messageRepository.findLatestPerRoom(roomIds).stream()
                .collect(Collectors.toMap(ChatMessage::getRoomId, Function.identity()));
        Map<Long, Long> unread = messageRepository.countUnreadPerRoom(viewerId, roomIds).stream()
                .collect(Collectors.toMap(RoomUnreadCount::getRoomId, RoomUnreadCount::getUnreadCount));
        Map<Long, List<RoomMemberPreview>> previews = participantRepository
                .findPreviews(roomIds, viewerId, MAX_PREVIEW_MEMBERS).stream()
                .collect(Collectors.groupingBy(RoomMemberPreview::getRoomId));
        Map<Long, MemberDisplay> displays = memberQueryService
                .findDisplaysByIds(membersOf(viewerId, rooms, previews, lastMessages));
        return rooms.stream().map(room -> toSummary(viewerId, room, lastMessages.get(room.getId()),
                unread.getOrDefault(room.getId(), 0L), previews.getOrDefault(room.getId(), List.of()), displays)).toList();
    }

    /** 받은 초대. 참여하기 전이므로 메시지는 읽지 않는다. */
    List<ChatInvitationResponse> invitations(Long viewerId, List<ChatInvitation> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> roomIds = rows.stream().map(ChatInvitation::getRoomId).toList();
        Map<Long, ChatRoom> rooms = roomRepository.findAllById(roomIds).stream()
                .collect(Collectors.toMap(ChatRoom::getId, Function.identity()));
        Map<Long, List<RoomMemberPreview>> previews = participantRepository
                .findPreviews(roomIds, viewerId, MAX_PREVIEW_MEMBERS).stream()
                .collect(Collectors.groupingBy(RoomMemberPreview::getRoomId));
        Set<Long> memberIds = rows.stream().map(ChatInvitation::getInviterId).collect(Collectors.toSet());
        previews.values().forEach(room -> room.forEach(member -> memberIds.add(member.getMemberId())));
        Map<Long, MemberDisplay> displays = memberQueryService.findDisplaysByIds(memberIds);
        return rows.stream().map(row -> {
            List<RoomMemberPreview> inRoom = previews.getOrDefault(row.getRoomId(), List.of());
            return new ChatInvitationResponse(row.getId(), row.getRoomId(), rooms.get(row.getRoomId()).getTitle(),
                    inRoom.stream().map(member -> displays.get(member.getMemberId())).filter(Objects::nonNull).toList(),
                    inRoom.isEmpty() ? 0 : inRoom.getFirst().getOtherCount(),
                    displays.get(row.getInviterId()), row.getCreatedAt());
        }).toList();
    }

    /** 목록에 나오는 회원 전부. 마지막 메시지를 보낸 사람은 이미 나갔거나 미리보기 4명 밖일 수 있다. */
    private static Set<Long> membersOf(Long viewerId, List<ChatRoom> rooms, Map<Long, List<RoomMemberPreview>> previews,
            Map<Long, ChatMessage> lastMessages) {
        Set<Long> ids = new HashSet<>();
        rooms.stream().filter(ChatRoom::isDirect).forEach(room -> ids.add(room.otherOf(viewerId)));
        previews.values().forEach(room -> room.forEach(member -> ids.add(member.getMemberId())));
        lastMessages.values().forEach(message -> ids.add(message.getSenderId()));
        return ids;
    }

    private static ChatRoomSummaryResponse toSummary(Long viewerId, ChatRoom room, ChatMessage last, long unreadCount,
            List<RoomMemberPreview> previews, Map<Long, MemberDisplay> displays) {
        List<Long> memberIds = room.isDirect() ? List.of(room.otherOf(viewerId))
                : previews.stream().map(RoomMemberPreview::getMemberId).toList();
        List<MemberDisplay> members = memberIds.stream().map(displays::get).filter(Objects::nonNull).toList();
        long participantCount = room.isDirect() ? 2
                : previews.isEmpty() ? 1 : previews.getFirst().getOtherCount() + 1;
        String displayName = !room.isDirect() ? room.getTitle()
                : members.isEmpty() ? null : members.getFirst().nickname();
        return new ChatRoomSummaryResponse(room.getId(), room.getType(), displayName, members, participantCount,
                toLastMessage(last, displays), unreadCount, room.getLastMessageAt(), ChatPhase.of(room, viewerId));
    }

    private static LastMessage toLastMessage(ChatMessage last, Map<Long, MemberDisplay> displays) {
        if (last == null) {
            return null;
        }
        MemberDisplay sender = displays.get(last.getSenderId());
        return new LastMessage(last.getContent(), last.getSenderId(),
                sender == null ? null : sender.nickname(), last.getCreatedAt());
    }
}
