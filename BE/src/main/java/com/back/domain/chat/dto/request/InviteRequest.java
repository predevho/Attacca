package com.back.domain.chat.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record InviteRequest(@NotEmpty @Size(max = 100, message = "한 번에 100명까지 초대할 수 있습니다.") List<@NotNull Long> memberIds) {
}
