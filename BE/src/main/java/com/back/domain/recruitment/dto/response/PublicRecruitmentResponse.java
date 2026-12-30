package com.back.domain.recruitment.dto.response;

import com.back.domain.recruitment.entity.PayType;
import com.back.global.storage.attachment.AttachmentResponse;
import java.time.LocalDateTime;
import java.util.List;

/** 비회원에게 보여 주는 공고. 작성자는 닉네임과 배지만 알리고 회원 id와 사진은 싣지 않는다. */
public record PublicRecruitmentResponse(
        Long id,
        Author author,
        String title,
        String description,
        List<RecruitmentPartResponse> parts,
        RegionResponse region,
        String location,
        PayType payType,
        String fee,
        LocalDateTime deadline,
        boolean closed,
        boolean full,
        List<AttachmentResponse> attachments,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public record Author(String nickname, boolean verified) {
    }

    public static PublicRecruitmentResponse from(RecruitmentPostingResponse p) {
        return new PublicRecruitmentResponse(p.id(), new Author(p.author().nickname(), p.author().verified()),
                p.title(), p.description(), p.parts(), p.region(), p.location(), p.payType(), p.fee(), p.deadline(),
                p.closed(), p.full(), p.attachments(), p.createdAt(), p.updatedAt());
    }
}
