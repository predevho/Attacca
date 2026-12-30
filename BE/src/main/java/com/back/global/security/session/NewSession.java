package com.back.global.security.session;

import java.time.Instant;

/**
 * 새로 만들 로그인 세션.
 *
 * @param refreshHash refresh 원문이 아니라 SHA-256 해시
 * @param device 화면에 보여 줄 기기 이름. User-Agent 원문이나 IP는 담지 않는다
 * @param latestEnd 계속 재발급해도 넘을 수 없는 끝 시각
 */
public record NewSession(String sid, Long memberId, String refreshHash, Instant createdAt,
        Instant expiresAt, Instant latestEnd, String device, ClientType clientType) {
}
