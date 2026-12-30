package com.back.domain.member.email;

/**
 * 코드로 확인한 이메일.
 *
 * @param subject 코드를 보낼 때 함께 적어 둔 값. 가입이면 비어 있다
 */
public record VerifiedEmail(String email, String subject) {
}
