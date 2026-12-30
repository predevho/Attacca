package com.back.global.security;

import java.util.Optional;

/** 회원의 지금 상태를 알려 주는 포트. 회원 데이터는 MEMBER 도메인의 것이므로 구현도 그쪽에 있다. */
public interface MemberAccessProvider {

    /** 없거나, 탈퇴했거나, 탈퇴를 신청한 회원이면 비어 있다. */
    Optional<MemberAccess> findActive(Long memberId);
}
