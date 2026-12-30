package com.back.global.security.session;

/** refresh 교체 결과. */
public enum RotateResult {
    /** 새 refresh로 바꿨다. */
    ROTATED,
    /** 방금 교체된 직전 토큰이다. 동시에 온 요청으로 보고 access만 준다. 저장된 값은 그대로다. */
    GRACE,
    /** 이미 교체된 옛 토큰이다. 탈취로 보고 이 세션을 지웠다. */
    REUSED,
    /** 세션이 없거나 토큰의 내용과 맞지 않는다. 아무것도 바꾸지 않았다. */
    INVALID
}
