package com.back.global;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

/** 헬스체크와 지표는 관리 포트에서만 답하고, 밖으로 열린 포트에는 없다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureObservability(tracing = false)
@ActiveProfiles("test")
class ManagementPortTest {

    @LocalManagementPort int managementPort;
    @Autowired TestRestTemplate rest;

    private ResponseEntity<String> management(String path) {
        return rest.getForEntity("http://localhost:" + managementPort + path, String.class);
    }

    @Test
    void 관리_포트에서_상태와_지표를_본다() {
        rest.getForEntity("/api/public/none", String.class);

        assertThat(management("/actuator/health").getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(management("/actuator/prometheus").getBody())
                .contains("http_server_requests_seconds_count", "hikaricp_connections", "member_withdrawal_overdue");
        assertThat(management("/actuator/env").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void 밖으로_열린_포트에서는_지표와_상태를_볼_수_없다() {
        for (String path : new String[] {"/actuator/health", "/actuator/prometheus", "/actuator"}) {
            assertThat(rest.getForEntity(path, String.class).getStatusCode().is2xxSuccessful()).as(path).isFalse();
        }
    }
}
