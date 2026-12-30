package com.back.global.security.session;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DeviceNameTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Mozilla/5.0 (Windows NT 10.0) AppleWebKit/537.36 Chrome/143.0 Safari/537.36 Edg/143.0 | Windows · Edge",
            "Mozilla/5.0 (iPhone; CPU iPhone OS 19_0 like Mac OS X) Version/19.0 Mobile Safari/604.1 | iPhone · Safari",
            "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36 SamsungBrowser/29.0 Chrome/140.0 Safari/537.36 | Android · 삼성 인터넷",
            "Mozilla/5.0 (iPhone; CPU iPhone OS 19_0 like Mac OS X) Mobile/15E148 KAKAOTALK 25.1.0 | iPhone · 카카오톡",
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10.15; rv:145.0) Gecko/20100101 Firefox/145.0 | Mac · Firefox",
            "curl/8.0 | 알 수 없는 기기",
            "| 알 수 없는 기기",
    })
    void 사람이_알아볼_이름으로_바꾼다(String userAgent, String expected) {
        assertThat(DeviceName.from(userAgent)).isEqualTo(expected);
    }
}
