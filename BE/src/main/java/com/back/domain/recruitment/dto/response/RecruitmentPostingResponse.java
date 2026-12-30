package com.back.domain.recruitment.dto.response;

import java.util.stream.Collectors;
import java.util.function.Function;
import java.util.Map;
import java.util.Comparator;
import com.back.domain.recruitment.entity.RecruitmentPart;
import com.back.domain.recruitment.dto.RecruitmentPartCount;
import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.member.entity.Instrument;
import com.back.domain.recruitment.entity.PayType;
import com.back.domain.recruitment.entity.RecruitmentPosting;
import com.back.domain.recruitment.entity.RecruitmentStatus;
import com.back.global.storage.attachment.AttachmentResponse;
import java.time.LocalDateTime;
import java.util.List;

public record RecruitmentPostingResponse(
        Long id,
        MemberDisplay author,
        String title,
        String description,
        List<RecruitmentPartResponse> parts,
        /** 지역과 보수 구분은 고르게 하기 전의 공고면 null이다. */
        RegionResponse region,
        String location,
        PayType payType,
        String fee,
        LocalDateTime deadline,
        RecruitmentStatus status,
        boolean closed,
        /** 모든 악기의 모집 인원이 찼다. 인원이 미정인 악기가 있으면 false다. */
        boolean full,
        List<AttachmentResponse> attachments,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    /** @param counts 이 공고의 악기별 지원 수. 지원이 없는 악기는 빠져 있다 */
    public static RecruitmentPostingResponse of(RecruitmentPosting p, MemberDisplay author, RegionResponse region,
            LocalDateTime now, List<RecruitmentPartCount> counts, List<AttachmentResponse> attachments) {
        Map<Instrument, RecruitmentPartCount> byInstrument = counts.stream()
                .collect(Collectors.toMap(RecruitmentPartCount::instrument, Function.identity()));
        List<RecruitmentPartResponse> parts = p.getParts().stream()
                .sorted(Comparator.comparing(RecruitmentPart::getInstrument))
                .map(part -> toPart(part, byInstrument.get(part.getInstrument())))
                .toList();
        return new RecruitmentPostingResponse(p.getId(), author, p.getTitle(), p.getDescription(), parts,
                region, p.getLocation(), p.getPayType(), p.getFee(), p.getDeadline(), p.getStatus(), p.isClosed(now),
                parts.stream().allMatch(RecruitmentPartResponse::full), attachments, p.getCreatedAt(),
                p.getUpdatedAt());
    }

    private static RecruitmentPartResponse toPart(RecruitmentPart part, RecruitmentPartCount count) {
        long accepted = count == null ? 0 : count.accepted();
        long applied = count == null ? 0 : count.applied();
        return new RecruitmentPartResponse(part.getInstrument(), part.getHeadcount(), accepted, applied,
                part.isFull(accepted));
    }
}
