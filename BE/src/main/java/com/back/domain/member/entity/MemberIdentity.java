package com.back.domain.member.entity;

import java.text.Normalizer;
import java.util.Locale;

/**
 * 회원을 가려내는 값의 모양을 맞춘다. 저장할 때와 찾을 때 같은 규칙을 써야 한다.
 *
 * <p>PostgreSQL은 대소문자를 구분하므로, 맞추지 않으면 {@code A@x.com}과 {@code a@x.com}이 다른 회원이 된다.
 */
public final class MemberIdentity {

    private MemberIdentity() {
    }

    public static String email(String value) {
        return value.strip().toLowerCase(Locale.ROOT);
    }

    /** 가입 때 소문자만 받으므로, 로그인 칸에 대문자로 써도 같은 아이디로 본다. */
    public static String loginId(String value) {
        return value.strip().toLowerCase(Locale.ROOT);
    }

    /**
     * 쓴 모양은 그대로 두고 한글 조합 방식만 맞춘다(NFC). 풀어쓴 한글은 눈에는 같아도 다른 글자로 저장된다.
     */
    public static String nickname(String value) {
        return Normalizer.normalize(value.strip(), Normalizer.Form.NFC);
    }
}
