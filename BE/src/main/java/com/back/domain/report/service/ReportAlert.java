package com.back.domain.report.service;

import com.back.domain.report.dto.ReportReceived;
import com.back.global.mail.MailProperties;
import jakarta.annotation.PreDestroy;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * 신고가 들어온 것을 관리자의 Discord로 알린다. 주소를 정하지 않았으면 아무 일도 하지 않는다.
 *
 * <p>종류와 번호, 관리 화면 주소만 보낸다. 회원이 쓴 글과 회원 정보는 우리 서버 밖으로 내보내지 않는다.
 * 보내지 못해도 신고는 이미 저장됐고 관리 화면에 보이므로 다시 보내지 않는다.
 */
@Slf4j
@Component
class ReportAlert {

    private static final int TIMEOUT_MS = 5000;
    private static final int MAX_PENDING = 100;

    private final String webhookUrl;
    private final String adminUrl;
    private final RestClient client;
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(MAX_PENDING), Thread.ofPlatform().name("report-alert-", 0).factory(),
            (task, pool) -> log.warn("밀린 신고 알림이 많아 하나를 보내지 않습니다."));

    ReportAlert(@Value("${app.report.discord-webhook-url}") String webhookUrl, MailProperties site) {
        this.webhookUrl = webhookUrl;
        this.adminUrl = site.siteUrl() + "/admin/reports";
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(TIMEOUT_MS);
        factory.setReadTimeout(TIMEOUT_MS);
        this.client = RestClient.builder().requestFactory(factory).build();
    }

    /** 신고가 커밋된 뒤에만 보낸다. 신고한 회원을 기다리게 하지 않는다. */
    @TransactionalEventListener
    public void on(ReportReceived report) {
        if (!webhookUrl.isBlank()) {
            executor.execute(() -> send(report));
        }
    }

    private void send(ReportReceived report) {
        String text = "새 신고: %s #%d%n%s".formatted(report.targetType().getLabel(), report.targetId(), adminUrl);
        try {
            client.post().uri(webhookUrl).contentType(MediaType.APPLICATION_JSON).body(Map.of("content", text))
                    .retrieve().toBodilessEntity();
        } catch (RestClientException | IllegalArgumentException e) {
            // 예외 메시지에는 웹훅 주소가 들어 있다. 주소를 알면 누구나 글을 쓸 수 있어 종류만 남긴다.
            log.warn("신고 알림을 보내지 못했습니다. 원인={}", e.getClass().getSimpleName());
        }
    }

    @PreDestroy
    void close() {
        executor.shutdown();
    }
}
