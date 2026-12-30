package com.back.support;

import com.back.domain.chat.dto.request.SendMessageRequest;
import java.util.UUID;

/** 새 번호를 붙인 채팅 메시지. */
public final class TestMessages {

    private TestMessages() {
    }

    public static SendMessageRequest message(String content) {
        return new SendMessageRequest(UUID.randomUUID(), content);
    }
}
