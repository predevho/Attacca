package com.back.domain.verifiedperformer.service;

import com.back.domain.verifiedperformer.entity.OwnershipCode;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 계정 확인 코드를 만든다. {@code ATTA-XXXX-XXXX-XXXX} 모양이다. */
@Component
@RequiredArgsConstructor
public class OwnershipCodes {

    static final Duration LIFETIME = Duration.ofDays(7);

    /** 눈으로 견주므로 헷갈리는 0과 O, 1과 I를 뺀 32자. */
    private static final String LETTERS = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final int GROUPS = 3;
    private static final int GROUP_LENGTH = 4;

    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    OwnershipCode issue() {
        String code = IntStream.range(0, GROUPS).mapToObj(group -> randomGroup())
                .collect(Collectors.joining("-", "ATTA-", ""));
        return new OwnershipCode(code, now().plus(LIFETIME));
    }

    LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private String randomGroup() {
        return random.ints(GROUP_LENGTH, 0, LETTERS.length())
                .mapToObj(index -> String.valueOf(LETTERS.charAt(index))).collect(Collectors.joining());
    }
}
