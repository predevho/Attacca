package com.back.global.security.jwt;

/**
 * 탈퇴를 취소할 수 있는 신청 하나.
 *
 * @param withdrawalId 신청 번호. 취소하고 다시 신청하면 달라진다
 * @param passwordVersion 본인 확인을 마쳤을 때의 비밀번호. 그 뒤 비밀번호를 재설정하면 옛 비밀번호로 받은 티켓은 못 쓴다
 */
public record WithdrawalClaims(Long memberId, String withdrawalId, String passwordVersion) {
}
