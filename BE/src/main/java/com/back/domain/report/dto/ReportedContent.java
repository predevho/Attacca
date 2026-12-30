package com.back.domain.report.dto;

/**
 * 신고된 것의 지금 상태. 신고 도메인은 대상 도메인의 엔티티를 모르고 이것만 본다.
 *
 * @param version 내용이 바뀔 때마다 오르는 수
 */
public record ReportedContent(Long id, Long ownerId, String title, int version, boolean hidden, boolean deleted) {

    public boolean isPublic() {
        return !hidden && !deleted;
    }
}
