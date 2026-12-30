package com.back.domain.member.email;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 서버 전체에서 용도마다 보낼 수 있는 메일 수. {@code app.email-code.*}.
 *
 * <p>여러 주소로 퍼붓는 요청이 메일 한도를 다 쓰지 못하게 한다. 용도별로 나눠, 가입 쪽이 막혀도 재설정은 된다.
 */
@ConfigurationProperties(prefix = "app.email-code")
public record EmailCodeProperties(int maxPerMinute, int maxPerHour) {
}
