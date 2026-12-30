package com.back.domain.notification.dto;

import com.back.domain.notification.entity.NotificationType;

/**
 * 다른 도메인이 알리는 사실. 문구와 보낼 곳은 알림 도메인이 정한다.
 *
 * @param sourceId 알릴 일이 일어난 지원이나 신청의 번호
 * @param targetId 눌렀을 때 열 공고의 번호. 없으면 null
 * @param subject 당시의 공고 제목이나 신청한 닉네임. 나중에 바뀌거나 지워져도 무슨 일인지 알 수 있게 한다
 * @param detail 상대나 관리자가 적은 사유. 없으면 null
 */
public record NewNotification(NotificationType type, Long recipientId, Long sourceId, Long targetId,
        String subject, String detail) {
}
