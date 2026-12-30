package com.back.domain.recruitment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 수락된 지원의 취소. 사유는 상대에게 보인다. */
public record CancelApplicationRequest(
        @NotBlank(message = "취소하는 이유를 적어 주세요.")
        @Size(max = 500, message = "취소 사유는 500자까지 적을 수 있습니다.") String reason) {
}
