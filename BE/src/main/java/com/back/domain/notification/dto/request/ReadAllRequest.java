package com.back.domain.notification.dto.request;

import jakarta.validation.constraints.NotNull;

/** 화면에서 본 가장 새 알림의 번호. 누르는 사이 온 알림은 읽은 것으로 하지 않는다. */
public record ReadAllRequest(@NotNull(message = "어디까지 읽었는지 필요합니다.") Long upToId) {
}
