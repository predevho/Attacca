package com.back.domain.recruitment.controller;

import com.back.domain.member.entity.Instrument;
import com.back.domain.recruitment.dto.RecruitmentScope;
import com.back.domain.recruitment.dto.RecruitmentSearch;
import com.back.domain.recruitment.dto.response.PublicRecruitmentResponse;
import com.back.domain.recruitment.dto.response.RegionOption;
import com.back.domain.recruitment.entity.PayType;
import com.back.domain.recruitment.service.RecruitmentPostingService;
import com.back.domain.recruitment.service.RegionCatalog;
import com.back.global.common.ApiResponse;
import com.back.global.common.TimeCursor;
import com.back.global.common.CursorPage;
import com.back.global.common.PageRequestPolicy;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로그인하지 않아도 되는 공고 조회. 읽기만 둔다.
 *
 * <p>회원용 주소와 나눈 까닭은 만료된 토큰 때문이다. 한 주소에서 둘 다 받으면 토큰이 만료된 회원이 401 대신
 * 비회원 응답을 받아, 토큰을 다시 발급받을 기회를 놓친다.
 */
@RestController
@RequestMapping("/api/v1/public/recruitments")
@RequiredArgsConstructor
public class RecruitmentPublicController {

    private final RecruitmentPostingService postingService;
    private final RegionCatalog regionCatalog;

    @GetMapping
    public ApiResponse<CursorPage<PublicRecruitmentResponse, TimeCursor>> list(
            @RequestParam(defaultValue = "OPEN") RecruitmentScope scope,
            @RequestParam(required = false) Instrument instrument,
            @RequestParam(required = false) String region,
            @RequestParam(required = false) PayType payType,
            @RequestParam(required = false) TimeCursor cursor,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(postingService.getPostings(
                new RecruitmentSearch(scope, instrument, region, payType), cursor, PageRequestPolicy.size(size))
                .map(PublicRecruitmentResponse::from));
    }

    /** 공고를 쓰거나 거를 때 고르는 지역. 회원도 이 주소를 쓴다. */
    @GetMapping("/regions")
    public ApiResponse<List<RegionOption>> regions() {
        return ApiResponse.success(regionCatalog.options());
    }

    @GetMapping("/{id}")
    public ApiResponse<PublicRecruitmentResponse> get(@PathVariable Long id) {
        return ApiResponse.success(PublicRecruitmentResponse.from(postingService.getPosting(id)));
    }
}
