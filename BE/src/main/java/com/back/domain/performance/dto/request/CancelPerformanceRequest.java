package com.back.domain.performance.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 공연 취소. 사유는 비회원을 포함해 공연을 보는 모두에게 보인다. */
public record CancelPerformanceRequest(
        @NotBlank(message = "취소하는 이유를 적어 주세요.")
        @Size(max = 500, message = "취소 사유는 500자까지 적을 수 있습니다.") String reason) {
}
