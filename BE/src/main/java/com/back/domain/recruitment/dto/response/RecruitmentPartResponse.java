package com.back.domain.recruitment.dto.response;

import com.back.domain.member.entity.Instrument;

/** {@code applied}는 확정된 사람을 포함한 살아 있는 지원 수, {@code full}이면 새 지원을 받지 않는다. */
public record RecruitmentPartResponse(Instrument instrument, Integer headcount, long accepted, long applied,
        boolean full) {
}
