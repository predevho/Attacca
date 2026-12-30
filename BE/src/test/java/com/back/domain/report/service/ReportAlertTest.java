package com.back.domain.report.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.back.domain.report.dto.ReportReceived;
import com.back.domain.report.entity.ReportTargetType;
import com.back.global.mail.MailProperties;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 밖으로 보내지 않고 이 컴퓨터에 띄운 서버로 받는다. */
@ExtendWith(OutputCaptureExtension.class)
class ReportAlertTest {

    private static final ReportReceived REPORT = new ReportReceived(ReportTargetType.PERFORMANCE, 12L);

    private final BlockingQueue<String> received = new LinkedBlockingQueue<>();
    private volatile int status = 204;
    private HttpServer server;
    private String url;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            received.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
        url = "http://localhost:" + server.getAddress().getPort() + "/secret-token";
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private ReportAlert alert(String webhookUrl) {
        return new ReportAlert(webhookUrl, new MailProperties("", "https://site.test"));
    }

    @Test
    void 종류와_번호와_관리_화면_주소만_보낸다() throws Exception {
        alert(url).on(REPORT);

        String body = received.poll(5, TimeUnit.SECONDS);
        assertThat(body).contains("새 신고: 공연 #12", "https://site.test/admin/reports");
    }

    @Test
    void 주소를_정하지_않았으면_보내지_않는다() throws Exception {
        alert("").on(REPORT);

        assertThat(received.poll(300, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void 실패해도_다음_신고를_보내고_로그에_주소를_남기지_않는다(CapturedOutput output) throws Exception {
        ReportAlert alert = alert(url);
        status = 500;
        alert.on(REPORT);
        assertThat(received.poll(5, TimeUnit.SECONDS)).isNotNull();
        alert.on(REPORT);
        assertThat(received.poll(5, TimeUnit.SECONDS)).isNotNull();

        assertThat(output.getAll()).contains("신고 알림을 보내지 못했습니다").doesNotContain("secret-token");
    }
}
