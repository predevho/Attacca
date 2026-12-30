package com.back.domain.report.service;

import com.back.domain.report.dto.ReportedContent;
import com.back.domain.report.entity.ReportTargetType;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 신고할 수 있는 것을 가진 도메인이 구현한다. 숨김 상태는 그 도메인이 갖고, 신고 도메인은 이것으로만 요청한다.
 * 잠그고 바꾸는 것은 신고 도메인의 트랜잭션 안에서 부른다.
 */
public interface ReportTarget {

    ReportTargetType type();

    /** 숨겼거나 지운 것도 찾는다. */
    Map<Long, ReportedContent> findAll(Set<Long> ids);

    /** 지금 숨겨져 있는 것의 번호. 지운 것은 뺀다. */
    Set<Long> findHiddenIds();

    /** 숨겼거나 지운 것도 커밋할 때까지 잠그고 읽는다. */
    Optional<ReportedContent> lock(Long id);

    /** 잠근 뒤에 부른다. */
    void hide(Long id, String reason);

    /** 잠근 뒤에 부른다. */
    void restore(Long id);
}
