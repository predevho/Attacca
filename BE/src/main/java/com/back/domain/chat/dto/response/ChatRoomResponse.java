package com.back.domain.chat.dto.response;

import com.back.domain.chat.dto.ChatPhase;
import com.back.domain.chat.dto.ParticipantView;
import com.back.domain.chat.entity.RoomType;
import com.back.domain.member.dto.MemberDisplay;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 방 생성·상세 응답. title 은 GROUP 만, participants 는 활성 참여자. 1:1은 상대가 나갔어도 두 사람이다.
 *
 * @param blockedByMe 내가 상대를 차단했는지. 상대가 나를 차단한 것은 알려 주지 않는다
 * @param invited 초대했지만 아직 참여하지 않은 회원. 거절한 회원도 똑같이 들어 있다. 1:1이면 비어 있다
 */
public record ChatRoomResponse(Long id, RoomType type, String title,
        List<ParticipantView> participants, LocalDateTime createdAt,
        ChatPhase phase, boolean blockedByMe, List<MemberDisplay> invited) {
}
