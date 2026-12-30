package com.back.domain.recruitment.dto.request;

import com.back.domain.member.entity.Instrument;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** 모집할 악기 하나. 인원을 비우면 미정이다. */
public record RecruitmentPartRequest(
        @NotNull Instrument instrument,
        @Min(value = 1, message = "모집 인원은 1명 이상이어야 합니다.")
        @Max(value = 999, message = "모집 인원은 999명까지 적을 수 있습니다.") Integer headcount) {
}
