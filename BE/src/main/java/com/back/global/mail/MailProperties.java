package com.back.global.mail;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code app.mail.*}.
 *
 * @param from 보내는 주소. 비어 있으면 메일을 보내지 않는다
 * @param siteUrl 메일에 적는 사이트 주소
 */
@ConfigurationProperties(prefix = "app.mail")
public record MailProperties(String from, String siteUrl) {
}
