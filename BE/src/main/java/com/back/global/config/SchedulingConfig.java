package com.back.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** {@code @Scheduled}를 켠다. 없으면 정해 둔 작업이 오류 없이 돌지 않는다. */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
