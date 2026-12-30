package com.back.domain.member.dto.request;

import jakarta.validation.constraints.NotBlank;

public record WithdrawalCancelRequest(@NotBlank String withdrawalTicket) {
}
