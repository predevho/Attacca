package com.back.domain.verifiedperformer.dto.response;

import com.back.domain.verifiedperformer.entity.NicknameChangeRequest;
import com.back.domain.verifiedperformer.entity.NicknameChangeStatus;
import java.time.LocalDateTime;

/** 닉네임 변경 신청. 내 신청 조회와 관리자 목록에 함께 쓴다. 탈퇴가 확정된 회원의 신청은 이름과 사유가 null이다. */
public record NicknameChangeResponse(
        Long id,
        Long memberId,
        String previousNickname,
        String requestedNickname,
        NicknameChangeStatus status,
        String decisionReason,
        LocalDateTime decidedAt,
        LocalDateTime createdAt) {

    public static NicknameChangeResponse from(NicknameChangeRequest request) {
        return new NicknameChangeResponse(request.getId(), request.getMemberId(), request.getPreviousNickname(),
                request.getRequestedNickname(), request.getStatus(), request.getDecisionReason(),
                request.getDecidedAt(), request.getCreatedAt());
    }
}
