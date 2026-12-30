package com.back.domain.recruitment.dto.response;

import java.util.List;

/** 고를 수 있는 지역 하나. 시·도의 children은 시·군·구이고, 나머지는 비어 있다. */
public record RegionOption(String code, String name, List<RegionOption> children) {
}
