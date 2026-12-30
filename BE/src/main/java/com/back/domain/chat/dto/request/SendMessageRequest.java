package com.back.domain.chat.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** 메시지 전송. {@code clientMessageId}는 보내는 기기가 메시지마다 새로 만들고, 다시 보낼 때는 같은 값을 쓴다. */
public record SendMessageRequest(
        @NotNull UUID clientMessageId,
        @NotBlank(message = "메시지를 입력해 주세요.")
        @Size(max = 2000, message = "메시지는 2000자까지 보낼 수 있습니다.") String content) {
}
