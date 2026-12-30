package com.back.domain.recruitment.dto;

import com.back.domain.member.entity.Instrument;
import com.back.domain.recruitment.entity.PayType;

/** 공고 목록의 조건. scope 말고는 null이면 거르지 않는다. */
public record RecruitmentSearch(RecruitmentScope scope, Instrument instrument, String region, PayType payType) {

    public static RecruitmentSearch of(RecruitmentScope scope) {
        return new RecruitmentSearch(scope, null, null, null);
    }
}
