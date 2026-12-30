package com.back.domain.member.dto.response;

import com.back.domain.member.email.EmailCodeStore;

/** 코드를 쓸 수 있는 시간과 다시 보낼 수 있을 때까지의 시간(초). */
public record EmailCodeResponse(long expiresIn, long resendAfter) {

    public static EmailCodeResponse sent() {
        return new EmailCodeResponse(EmailCodeStore.CODE_TTL.toSeconds(), EmailCodeStore.RESEND_AFTER.toSeconds());
    }
}
