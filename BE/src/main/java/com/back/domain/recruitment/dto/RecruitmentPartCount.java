package com.back.domain.recruitment.dto;

import com.back.domain.member.entity.Instrument;

/** 한 악기의 확정 인원과 살아 있는 지원 수. {@code applied}는 수락된 지원을 포함한다. */
public record RecruitmentPartCount(Long postingId, Instrument instrument, Long accepted, Long applied) {
}
