package com.back.domain.recruitment.service;

import com.back.domain.recruitment.repository.RecruitmentApplicationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 모집으로 이어진 사이인지 다른 도메인이 물어볼 때 쓴다. */
@Service
@RequiredArgsConstructor
public class RecruitmentRelations {

    private final RecruitmentApplicationRepository applicationRepository;

    /** 한 사람이 다른 사람의 공고에 지원해, 그 지원이 대기 중이거나 수락된 상태인가. */
    @Transactional(readOnly = true)
    public boolean areAuthorAndApplicant(Long memberId, Long otherId) {
        return applicationRepository.existsActiveBetween(memberId, otherId);
    }
}
