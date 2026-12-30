package com.back.domain.recruitment.entity;

import com.back.domain.member.entity.Instrument;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 작성자가 적는 공고 내용.
 *
 * @param headcounts 악기와 모집 인원. 인원이 null이면 미정
 * @param location 지역을 고른 뒤 더 적는 자세한 위치
 * @param fee 보수 금액과 조건
 * @param deadline null이면 상시 모집
 */
public record RecruitmentDetails(String title, String description, Map<Instrument, Integer> headcounts,
        String regionCode, String location, PayType payType, String fee, LocalDateTime deadline) {
}
