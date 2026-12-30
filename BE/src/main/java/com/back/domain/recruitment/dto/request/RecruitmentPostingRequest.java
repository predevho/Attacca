package com.back.domain.recruitment.dto.request;

import java.util.Map;
import java.util.EnumMap;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.Valid;
import com.back.global.exception.ErrorCode;
import com.back.global.exception.BusinessException;
import com.back.domain.member.entity.Instrument;
import com.back.domain.recruitment.entity.PayType;
import com.back.domain.recruitment.entity.RecruitmentDetails;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

/** 공고 등록/수정 공용 요청(전체 교체). */
public record RecruitmentPostingRequest(
        @NotBlank(message = "제목을 입력해 주세요.")
        @Size(max = 100, message = "제목은 100자를 넘을 수 없습니다.") String title,
        @Size(max = 2000, message = "설명은 2000자를 넘을 수 없습니다.") String description,
        @NotEmpty(message = "모집 파트를 하나 이상 선택해 주세요.") List<@NotNull @Valid RecruitmentPartRequest> parts,
        @NotBlank(message = "활동 지역을 골라 주세요.") String region,
        @Size(max = 200, message = "활동 지역/장소는 200자를 넘을 수 없습니다.") String location,
        @NotNull(message = "보수를 골라 주세요.") PayType payType,
        @Size(max = 200, message = "보수 안내는 200자를 넘을 수 없습니다.") String fee,
        LocalDateTime deadline,
        @Size(max = 5, message = "첨부 파일은 최대 5개까지 추가할 수 있습니다.")
        List<Long> attachmentIds) {

    public RecruitmentPostingRequest(String title, String description, List<RecruitmentPartRequest> parts,
            String region, String location, PayType payType, String fee, LocalDateTime deadline) {
        this(title, description, parts, region, location, payType, fee, deadline, List.of());
    }

    public RecruitmentDetails toDetails() {
        return new RecruitmentDetails(title, description, headcounts(), region, location, payType, fee, deadline);
    }

    /** 악기와 모집 인원. 같은 악기를 두 번 넣으면 거절한다. */
    public Map<Instrument, Integer> headcounts() {
        Map<Instrument, Integer> headcounts = new EnumMap<>(Instrument.class);
        for (RecruitmentPartRequest part : parts) {
            if (headcounts.containsKey(part.instrument())) {
                throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
            }
            headcounts.put(part.instrument(), part.headcount());
        }
        return headcounts;
    }
}
