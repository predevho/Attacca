package com.back.domain.chat.dto.response;

import com.back.domain.member.dto.MemberDisplay;
import java.time.LocalDateTime;
import java.util.UUID;

/** 메시지 응답. sender 는 MEMBER 협력으로 파생한 표시정보, clientMessageId 는 보낸 기기가 자기 말풍선을 찾는 번호. */
public record ChatMessageResponse(Long id, Long roomId, MemberDisplay sender, String content,
        LocalDateTime createdAt, UUID clientMessageId) {
}
