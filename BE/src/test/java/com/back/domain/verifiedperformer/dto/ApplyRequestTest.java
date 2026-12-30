package com.back.domain.verifiedperformer.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.back.domain.verifiedperformer.dto.request.ApplyRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ApplyRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @ParameterizedTest
    @CsvSource({"https://a.com/, 500, true", "https://a.com/, 501, false", "HTTPS://a.com/, 20, true",
            "javascript:, 20, false"})
    @DisplayName("증빙 링크는 http(s) 주소만, DB 열 길이인 500자까지 받는다")
    void evidenceUrl(String prefix, int length, boolean valid) {
        String url = prefix + "x".repeat(length - prefix.length());

        assertThat(validator.validate(new ApplyRequest("사유", List.of(url), true)).isEmpty()).isEqualTo(valid);
    }

    @Test
    void 증빙_링크에_null을_넣을_수_없다() {
        ApplyRequest request = new ApplyRequest("사유", Collections.singletonList(null), true);

        assertThat(validator.validate(request)).hasSize(1);
    }
}
