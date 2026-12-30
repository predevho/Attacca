package com.back.support;

import com.back.domain.member.entity.Instrument;
import com.back.domain.recruitment.dto.request.RecruitmentPartRequest;
import com.back.domain.recruitment.entity.PayType;
import com.back.domain.recruitment.entity.RecruitmentDetails;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 모집 공고 시험 자료. */
public final class TestRecruitment {

    /** 서울특별시 서초구. */
    public static final String SEOCHO = "11650";

    private TestRecruitment() {
    }

    /** 서초구에서 유급으로 모집하는 공고. */
    public static RecruitmentDetails details(String title, Map<Instrument, Integer> parts, LocalDateTime deadline) {
        return new RecruitmentDetails(title, "설명", parts, SEOCHO, "예술의전당 근처", PayType.PAID, "회당 5만원", deadline);
    }

    /** 모든 악기에 같은 인원을 넣는다. */
    public static Map<Instrument, Integer> parts(Integer headcount, Instrument... instruments) {
        Map<Instrument, Integer> parts = new LinkedHashMap<>();
        for (Instrument instrument : instruments) {
            parts.put(instrument, headcount);
        }
        return parts;
    }

    public static List<RecruitmentPartRequest> partRequests(Integer headcount, Instrument... instruments) {
        return Arrays.stream(instruments).map(i -> new RecruitmentPartRequest(i, headcount)).toList();
    }
}
