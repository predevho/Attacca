package com.back.domain.verifiedperformer.service;

import com.back.domain.member.service.MemberLocks;
import com.back.domain.member.service.MemberNicknames;
import com.back.domain.notification.dto.NewNotification;
import com.back.domain.notification.entity.NotificationType;
import com.back.domain.notification.service.NotificationRecorder;
import com.back.domain.verifiedperformer.dto.request.NicknameChangeCreateRequest;
import com.back.domain.verifiedperformer.dto.response.NicknameChangeResponse;
import com.back.domain.verifiedperformer.entity.NicknameChangeRequest;
import com.back.domain.verifiedperformer.entity.NicknameChangeStatus;
import com.back.domain.verifiedperformer.entity.VerificationApplication;
import com.back.domain.verifiedperformer.entity.VerificationStatus;
import com.back.domain.verifiedperformer.repository.NicknameChangeRequestRepository;
import com.back.domain.verifiedperformer.repository.VerificationApplicationRepository;
import com.back.global.common.CursorPage;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 인증 연주자의 닉네임 변경 신청과 심사. (DOMAIN-VERIFIED-PERFORMER-STATUTE §4.4)
 *
 * <p>인증은 이름을 믿고 준 것이라 이름이 바뀌면 다시 확인한다. 심사하는 동안 기존 이름과 배지는 그대로다.
 * 잠그는 순서는 언제나 회원 행, 닉네임이다.
 */
@Service
@RequiredArgsConstructor
public class NicknameChangeService {

    private final NicknameChangeRequestRepository repository;
    private final VerificationApplicationRepository verifications;
    private final MemberLocks memberLocks;
    private final MemberNicknames memberNicknames;
    private final NotificationRecorder notifications;

    @Transactional
    public NicknameChangeResponse request(Long memberId, NicknameChangeCreateRequest body) {
        String current = memberLocks.lockActive(memberId);
        Long verificationId = verifications.findByMemberIdAndStatus(memberId, VerificationStatus.APPROVED)
                .map(VerificationApplication::getId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NICKNAME_APPROVAL_NOT_NEEDED));
        if (repository.findByMemberIdAndStatus(memberId, NicknameChangeStatus.PENDING).isPresent()) {
            throw new BusinessException(ErrorCode.NICKNAME_CHANGE_ALREADY_PENDING);
        }
        if (body.nickname().equals(current)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "지금 쓰는 닉네임과 같습니다.");
        }
        memberNicknames.claim(body.nickname(), memberId);
        return NicknameChangeResponse.from(repository.save(
                NicknameChangeRequest.create(memberId, verificationId, current, body.nickname())));
    }

    /** 내 최근 신청. 신청한 적이 없으면 null. */
    @Transactional(readOnly = true)
    public NicknameChangeResponse getMyLatest(Long memberId) {
        return repository.findTopByMemberIdOrderByIdDesc(memberId).map(NicknameChangeResponse::from).orElse(null);
    }

    /**
     * 화면에서 본 내 신청을 취소한다. 그 사이 처리됐거나 다른 탭에서 새로 신청했으면 409로 알려
     * 화면이 다시 읽게 한다. 번호를 보지 않으면 옛 화면이 새 신청을 취소한다.
     */
    @Transactional
    public NicknameChangeResponse cancel(Long memberId, Long requestId) {
        memberLocks.lockActive(memberId);
        NicknameChangeRequest request = repository.findByMemberIdAndStatus(memberId, NicknameChangeStatus.PENDING)
                .filter(found -> found.getId().equals(requestId))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_APPLICATION_STATE));
        request.cancel();
        return NicknameChangeResponse.from(request);
    }

    @Transactional(readOnly = true)
    public CursorPage<NicknameChangeResponse, Long> getRequests(NicknameChangeStatus status, Long cursor, int size) {
        return CursorPage.of(repository.findByStatusAndIdLessThanOrderByIdDesc(status,
                        cursor == null ? Long.MAX_VALUE : cursor, Limit.of(size + 1)),
                size, NicknameChangeRequest::getId, rows -> rows.stream().map(NicknameChangeResponse::from).toList());
    }

    /** 인증이 회수되거나 탈퇴를 신청하면 신청도 함께 끝나므로, 심사 중이면 아직 인증된 회원이다. */
    @Transactional
    public NicknameChangeResponse approve(Long requestId, Long adminId) {
        NicknameChangeRequest request = lockRequest(requestId);
        request.approve(adminId);
        memberNicknames.change(request.getMemberId(), request.getRequestedNickname());
        announce(NotificationType.NICKNAME_APPROVED, request);
        return NicknameChangeResponse.from(request);
    }

    @Transactional
    public NicknameChangeResponse reject(Long requestId, Long adminId, String reason) {
        NicknameChangeRequest request = lockRequest(requestId);
        request.reject(adminId, reason);
        announce(NotificationType.NICKNAME_REJECTED, request);
        return NicknameChangeResponse.from(request);
    }

    private void announce(NotificationType type, NicknameChangeRequest request) {
        notifications.record(new NewNotification(type, request.getMemberId(), request.getId(), null,
                request.getRequestedNickname(), request.getDecisionReason()));
    }

    private NicknameChangeRequest lockRequest(Long requestId) {
        memberLocks.lock(repository.findMemberId(requestId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NICKNAME_CHANGE_NOT_FOUND)));
        return repository.findById(requestId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NICKNAME_CHANGE_NOT_FOUND));
    }
}
