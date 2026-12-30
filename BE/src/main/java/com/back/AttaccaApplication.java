package com.back;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AttaccaApplication {

    public static void main(String[] args) {
        // 시각을 시간대 없이 한국 시각으로 저장한다. 실행 옵션을 빠뜨려도 어긋나지 않게 여기서 정한다.
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
        SpringApplication.run(AttaccaApplication.class, args);
    }

}
