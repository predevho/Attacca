package com.back.domain.recruitment.dto.response;

/** 공고의 지역. 이름은 상위 지역까지 붙인다. 예: "서울특별시 서초구" */
public record RegionResponse(String code, String name) {
}
