package com.back.domain.recruitment.dto.response;

import com.back.domain.recruitment.dto.PostingBrief;
import com.back.domain.recruitment.dto.PostingState;
import com.back.domain.recruitment.entity.CancelParty;
import com.back.domain.member.entity.Instrument;
import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.recruitment.entity.RecruitmentApplication;
import com.back.domain.recruitment.entity.RecruitmentApplicationStatus;
import java.time.LocalDateTime;

public record RecruitmentApplicationResponse(
        Long id,
        Long postingId,
        /**
         * 어느 공고에 지원했는지. 제목이 없으면 '내 지원 현황'에서 "공고 #1"로만 보여
         * 지원이 여러 건일 때 구분이 안 된다(2026-09-09 화면에서 확인).
         * 삭제된 공고를 가리키면 null 이다.
         */
        String postingTitle,
        /** VISIBLE과 ABANDONED일 때만 공고를 열 수 있다. */
        PostingState postingState,
        MemberDisplay applicant,
        Instrument instrument,
        String message,
        RecruitmentApplicationStatus status,
        /** 수락된 뒤 취소됐을 때만 있다. */
        Cancellation cancellation,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public record Cancellation(CancelParty by, String reason, LocalDateTime canceledAt) {
    }

    public static RecruitmentApplicationResponse of(RecruitmentApplication a,
            MemberDisplay applicant, PostingBrief posting) {
        return new RecruitmentApplicationResponse(a.getId(), a.getPostingId(), posting.title(), posting.state(),
                applicant, a.getInstrument(), a.getMessage(), a.getStatus(),
                a.getCanceledBy() == null ? null
                        : new Cancellation(a.getCanceledBy(), a.getCancelReason(), a.getCanceledAt()),
                a.getCreatedAt(), a.getUpdatedAt());
    }
}
