package com.back.domain.notification.dto.request;

import jakarta.validation.constraints.NotNull;

public record EmailSettingRequest(@NotNull(message = "받을지 여부가 필요합니다.") Boolean enabled) {
}
