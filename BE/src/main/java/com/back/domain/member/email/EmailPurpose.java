package com.back.domain.member.email;

/** 이메일을 확인하는 이유. 한쪽에서 받은 코드와 증표를 다른 쪽에 쓸 수 없다. */
public enum EmailPurpose {
    SIGNUP,
    PASSWORD_RESET,
    /** 로그인한 소셜 회원의 탈퇴. 로그인하지 않은 요청으로는 쓸 수 없다. */
    WITHDRAWAL
}
