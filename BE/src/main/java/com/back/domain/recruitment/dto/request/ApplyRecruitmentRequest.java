package com.back.domain.recruitment.dto.request;

import jakarta.validation.constraints.NotNull;
import com.back.domain.member.entity.Instrument;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 공고 지원 요청. 공고가 모집하는 악기 하나를 고른다. */
public record ApplyRecruitmentRequest(
        @NotNull(message = "지원할 파트를 골라 주세요.") Instrument instrument,
        @NotBlank(message = "지원 메시지를 입력해 주세요.")
        @Size(max = 1000, message = "지원 메시지는 1000자를 넘을 수 없습니다.") String message) {
}
