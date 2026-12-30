package com.back.domain.verifiedperformer.service;

import com.back.domain.verifiedperformer.entity.NicknameChangeRequest;
import com.back.domain.verifiedperformer.entity.NicknameChangeStatus;
import com.back.domain.verifiedperformer.repository.NicknameChangeRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 심사 중인 신청이 잡아 둔 닉네임. 회원의 닉네임을 쓰는 곳과 회원의 상태를 바꾸는 곳이 함께 쓴다.
 *
 * <p>{@link NicknameChangeService}는 회원 도메인을 쓰므로, 회원 도메인이 부를 것은 여기에 따로 둔다.
 * 취소하고 지울 때는 회원 행을 먼저 잠가야 한다.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class NicknameReservations {

    private final NicknameChangeRequestRepository repository;

    public boolean isReservedByOther(String nickname, Long memberId) {
        return repository.existsPending(nickname, memberId);
    }

    /** 인증이 회수됐거나 탈퇴를 신청했다. 잡아 둔 이름을 풀고, 탈퇴를 취소해도 되살리지 않는다. */
    public void cancelFor(Long memberId) {
        repository.findByMemberIdAndStatus(memberId, NicknameChangeStatus.PENDING)
                .ifPresent(NicknameChangeRequest::cancel);
    }

    /** 탈퇴가 확정된 회원의 이력에서 이름과 사유를 지운다. */
    public void eraseFor(Long memberId) {
        repository.findByMemberId(memberId).forEach(NicknameChangeRequest::erase);
    }
}
