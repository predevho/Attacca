package com.back.domain.chat.dto.response;

import com.back.domain.member.dto.MemberDisplay;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 받은 단체방 초대. 수락하기 전이므로 메시지는 담지 않는다.
 *
 * @param title 정한 이름. 없으면 null이고 화면이 members로 만든다
 * @param members 방에 있는 사람 최대 4명
 */
public record ChatInvitationResponse(Long id, Long roomId, String title, List<MemberDisplay> members,
        long participantCount, MemberDisplay inviter, LocalDateTime createdAt) {
}
