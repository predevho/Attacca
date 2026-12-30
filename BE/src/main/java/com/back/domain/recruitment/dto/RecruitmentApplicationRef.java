package com.back.domain.recruitment.dto;

/** 지원을 처리하기 전에 무엇을 잠가야 하는지. 지원 자체는 잠근 뒤에 읽는다. */
public record RecruitmentApplicationRef(Long postingId, Long applicantId) {
}
