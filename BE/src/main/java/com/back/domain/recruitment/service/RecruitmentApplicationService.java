package com.back.domain.recruitment.service;

import com.back.domain.recruitment.entity.RecruitmentPart;
import com.back.domain.recruitment.entity.CancelParty;
import com.back.domain.recruitment.dto.RecruitmentPartCount;
import com.back.domain.recruitment.dto.RecruitmentApplicationRef;
import com.back.domain.member.service.MemberLocks;
import com.back.domain.member.entity.Instrument;
import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.member.service.MemberQueryService;
import com.back.domain.notification.dto.NewNotification;
import com.back.domain.notification.entity.NotificationType;
import com.back.domain.notification.service.NotificationRecorder;
import com.back.domain.recruitment.dto.PostingBrief;
import com.back.domain.recruitment.dto.request.ApplyRecruitmentRequest;
import com.back.domain.recruitment.dto.response.RecruitmentApplicationResponse;
import com.back.domain.recruitment.entity.RecruitmentApplication;
import com.back.domain.recruitment.entity.RecruitmentApplicationStatus;
import com.back.domain.recruitment.entity.RecruitmentPosting;
import com.back.domain.recruitment.repository.RecruitmentApplicationRepository;
import com.back.global.common.TimeCursor;
import com.back.global.common.CursorPage;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 공고 지원 생성/조회/상태전이. 활성 지원(PENDING/ACCEPTED) 유일.
 * 지원자 표시정보는 MEMBER 협력(배치)으로 파생한다.
 */
@Service
@RequiredArgsConstructor
public class RecruitmentApplicationService {

    private static final List<RecruitmentApplicationStatus> ACTIVE_STATUSES =
            List.of(RecruitmentApplicationStatus.PENDING, RecruitmentApplicationStatus.ACCEPTED);

    private final RecruitmentApplicationRepository applicationRepository;
    private final RecruitmentPostingService postingService;
    private final MemberQueryService memberQueryService;
    private final MemberLocks memberLocks;
    private final NotificationRecorder notifications;

    @Transactional
    public RecruitmentApplicationResponse apply(Long applicantId, Long postingId,
            ApplyRecruitmentRequest request) {
        memberLocks.lockAll(new HashSet<>(List.of(applicantId, postingService.findAuthorId(postingId))));
        memberLocks.lockActive(applicantId);
        RecruitmentPosting posting = postingService.lockVisible(postingId);
        if (posting.getAuthorId().equals(applicantId)) {
            throw new BusinessException(ErrorCode.CANNOT_APPLY_OWN_RECRUITMENT);
        }
        if (posting.isClosed(LocalDateTime.now())) {
            throw new BusinessException(ErrorCode.RECRUITMENT_CLOSED);
        }
        if (applicationRepository.existsByPostingIdAndApplicantIdAndStatusIn(postingId, applicantId,
                ACTIVE_STATUSES)) {
            throw new BusinessException(ErrorCode.ALREADY_APPLIED);
        }
        requireRoom(posting, request.instrument());
        RecruitmentApplication saved = applicationRepository.save(RecruitmentApplication.apply(
                postingId, applicantId, request.instrument(), request.message()));
        announce(NotificationType.RECRUITMENT_APPLIED, posting.getAuthorId(), saved, posting);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public CursorPage<RecruitmentApplicationResponse, TimeCursor> getApplicationsForPosting(Long requesterId,
            Long postingId, TimeCursor cursor, int size) {
        RecruitmentPosting posting = postingService.findVisible(postingId);
        if (!posting.getAuthorId().equals(requesterId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return toPage(applicationRepository.findByPosting(postingId, TimeCursor.orLatest(cursor),
                Limit.of(size + 1)), size);
    }

    /**
     * 이 공고에 내가 낸 가장 최근 지원. 없으면 null.
     * 화면이 "이미 지원했는지"를 미리 보여주는 데 쓴다. 공고 응답은 회원과 상관없는 내용만 담으므로 따로 둔다.
     */
    @Transactional(readOnly = true)
    public RecruitmentApplicationResponse getMyApplicationForPosting(Long applicantId,
            Long postingId) {
        postingService.findVisible(postingId);
        return applicationRepository
                .findFirstByPostingIdAndApplicantIdOrderByCreatedAtDescIdDesc(postingId, applicantId)
                .map(this::toResponse)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public CursorPage<RecruitmentApplicationResponse, TimeCursor> getMyApplications(Long applicantId,
            TimeCursor cursor, int size) {
        return toPage(applicationRepository.findByApplicant(applicantId, TimeCursor.orLatest(cursor),
                Limit.of(size + 1)), size);
    }

    @Transactional
    public RecruitmentApplicationResponse accept(Long requesterId, Long applicationId) {
        RecruitmentApplicationRef ref = findRef(applicationId);
        // 회원 → 공고 순서로 잠근다. 활동 여부는 권한을 확인한 뒤에 알린다.
        memberLocks.lockAll(new HashSet<>(List.of(requesterId, ref.applicantId())));
        boolean applicantActive = memberLocks.tryLockActive(ref.applicantId());
        RecruitmentPosting posting = lockAsAuthor(ref, requesterId);
        if (!applicantActive) {
            throw new BusinessException(ErrorCode.RECRUITMENT_APPLICANT_INACTIVE);
        }
        RecruitmentApplication application = find(applicationId);
        application.requirePending();
        requireRoom(posting, application.getInstrument());
        application.accept();
        announce(NotificationType.RECRUITMENT_ACCEPTED, ref.applicantId(), application, posting);
        return toResponse(application);
    }

    @Transactional
    public RecruitmentApplicationResponse reject(Long requesterId, Long applicationId) {
        RecruitmentApplicationRef ref = findRef(applicationId);
        memberLocks.lockAll(new HashSet<>(List.of(requesterId, ref.applicantId())));
        RecruitmentPosting posting = lockAsAuthor(ref, requesterId);
        RecruitmentApplication application = find(applicationId);
        application.reject();
        announce(NotificationType.RECRUITMENT_REJECTED, ref.applicantId(), application, posting);
        return toResponse(application);
    }

    @Transactional
    public RecruitmentApplicationResponse withdraw(Long requesterId, Long applicationId) {
        RecruitmentApplicationRef ref = findRef(applicationId);
        postingService.lock(ref.postingId());
        if (!ref.applicantId().equals(requesterId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        RecruitmentApplication application = find(applicationId);
        application.withdraw();
        return toResponse(application);
    }

    /** 수락된 지원을 지원자나 작성자가 취소한다. 공고를 닫았거나 지운 뒤에도 할 수 있다. */
    @Transactional
    public RecruitmentApplicationResponse cancel(Long requesterId, Long applicationId, String reason) {
        RecruitmentApplicationRef ref = findRef(applicationId);
        Long authorId = postingService.findAuthorIdEvenIfDeleted(ref.postingId());
        CancelParty by;
        if (ref.applicantId().equals(requesterId)) {
            by = CancelParty.APPLICANT;
        } else if (authorId.equals(requesterId)) {
            by = CancelParty.AUTHOR;
        } else {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        // 회원 → 공고 순서로 잠근다. 상대의 탈퇴가 확정되는 중이면 그 뒤에 이어 처리해 지운 알림을 다시 만들지 않는다.
        memberLocks.lockAll(new HashSet<>(List.of(ref.applicantId(), authorId)));
        RecruitmentPosting posting = postingService.lock(ref.postingId());
        RecruitmentApplication application = find(applicationId);
        application.cancel(by, reason, LocalDateTime.now());
        announce(NotificationType.RECRUITMENT_CANCELED, by == CancelParty.APPLICANT ? authorId : ref.applicantId(),
                application, posting);
        return toResponse(application);
    }

    /** 공고를 지운 뒤에도 무슨 일인지 알 수 있도록 당시의 제목과 취소 사유를 함께 남긴다. */
    private void announce(NotificationType type, Long recipientId, RecruitmentApplication application,
            RecruitmentPosting posting) {
        notifications.record(new NewNotification(type, recipientId, application.getId(), posting.getId(),
                posting.getTitle(), application.getCancelReason()));
    }

    /** 그 악기를 모집하고 자리가 남았는지. 공고를 잠근 뒤에 불러야 센 수가 바뀌지 않는다. */
    private void requireRoom(RecruitmentPosting posting, Instrument instrument) {
        RecruitmentPart part = posting.findPart(instrument)
                .orElseThrow(() -> new BusinessException(ErrorCode.RECRUITMENT_PART_NOT_FOUND));
        long accepted = applicationRepository.countActiveByPart(List.of(posting.getId())).stream()
                .filter(count -> count.instrument() == instrument)
                .mapToLong(RecruitmentPartCount::accepted).sum();
        if (part.isFull(accepted)) {
            throw new BusinessException(ErrorCode.RECRUITMENT_PART_FULL);
        }
    }

    /** 작성자를 먼저 잠그고 부른다. 기다리는 사이 탈퇴를 신청했으면 감춘 공고이므로 처리하지 않는다. */
    private RecruitmentPosting lockAsAuthor(RecruitmentApplicationRef ref, Long requesterId) {
        RecruitmentPosting posting = postingService.lockVisible(ref.postingId());
        if (!posting.getAuthorId().equals(requesterId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return posting;
    }

    private RecruitmentApplicationRef findRef(Long applicationId) {
        return applicationRepository.findRefById(applicationId).orElseThrow(
                () -> new BusinessException(ErrorCode.RECRUITMENT_APPLICATION_NOT_FOUND));
    }

    /** 공고를 잠근 뒤에 부른다. 먼저 읽으면 그 사이 바뀐 상태를 모른다. */
    private RecruitmentApplication find(Long applicationId) {
        return applicationRepository.findById(applicationId).orElseThrow(
                () -> new BusinessException(ErrorCode.RECRUITMENT_APPLICATION_NOT_FOUND));
    }

    private RecruitmentApplicationResponse toResponse(RecruitmentApplication application) {
        return toResponses(List.of(application)).get(0);
    }

    private CursorPage<RecruitmentApplicationResponse, TimeCursor> toPage(List<RecruitmentApplication> rows,
            int size) {
        return CursorPage.of(rows, size, a -> new TimeCursor(a.getCreatedAt(), a.getId()), this::toResponses);
    }

    private List<RecruitmentApplicationResponse> toResponses(List<RecruitmentApplication> applications) {
        Map<Long, MemberDisplay> applicants = memberQueryService.findDisplaysByIds(applications.stream()
                .map(RecruitmentApplication::getApplicantId).collect(Collectors.toSet()));
        Map<Long, PostingBrief> postings = postingService.findBriefs(applications.stream()
                .map(RecruitmentApplication::getPostingId).collect(Collectors.toSet()));
        return applications.stream().map(a -> RecruitmentApplicationResponse.of(a,
                applicants.get(a.getApplicantId()), postings.get(a.getPostingId()))).toList();
    }
}
