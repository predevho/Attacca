package com.back.domain.member.dto.response;

import java.time.LocalDateTime;

/** @param deadline 이 시각 전까지 취소할 수 있다 */
public record WithdrawalResponse(LocalDateTime deadline) {
}
