package com.back.domain.recruitment.service;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import com.back.domain.recruitment.repository.RecruitmentApplicationRepository;
import com.back.domain.recruitment.dto.RecruitmentPartCount;
import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.member.dto.MemberStanding;
import com.back.domain.member.entity.Instrument;
import com.back.domain.member.service.MemberQueryService;
import com.back.domain.recruitment.dto.request.RecruitmentPostingRequest;
import com.back.domain.recruitment.dto.response.RecruitmentPostingResponse;
import com.back.domain.recruitment.dto.PostingBrief;
import com.back.domain.recruitment.dto.PostingState;
import com.back.domain.recruitment.dto.RecruitmentSearch;
import com.back.domain.recruitment.entity.RecruitmentDetails;
import com.back.domain.recruitment.entity.RecruitmentPosting;
import com.back.domain.recruitment.entity.RecruitmentPostingAttachment;
import com.back.domain.recruitment.repository.RecruitmentPostingAttachmentRepository;
import com.back.domain.recruitment.repository.RecruitmentPostingRepository;
import com.back.global.common.TimeCursor;
import com.back.global.common.CursorPage;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.storage.attachment.AttachmentResponse;
import com.back.global.storage.metadata.FileMetadata;
import com.back.global.storage.FileService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 구인 공고 등록/조회/목록/수정/마감/삭제. 등록 자격은 인증 회원 누구나.
 * 작성자 표시정보는 MEMBER 협력(배치)으로 파생한다.
 */
@Service
@RequiredArgsConstructor
public class RecruitmentPostingService {

    private final RecruitmentPostingRepository postingRepository;
    private final RecruitmentApplicationRepository applicationRepository;
    private final MemberQueryService memberQueryService;
    private final RecruitmentPostingAttachmentRepository attachmentRepository;
    private final FileService fileService;
    private final RegionCatalog regionCatalog;

    @Transactional
    public RecruitmentPostingResponse register(Long authorId, RecruitmentPostingRequest request) {
        regionCatalog.requireSelectable(request.region(), null);
        RecruitmentPosting saved = postingRepository.save(RecruitmentPosting.create(authorId, request.toDetails()));
        attachTemporaryFiles(saved, authorId, request.attachmentIds());
        return toResponse(saved);
    }

    /** 본문, 파트, 지원 수를 따로 읽으므로 같은 시점으로 읽는다. 그 사이 공고가 바뀌면 새 파트에 옛 인원이 붙는다. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public RecruitmentPostingResponse getPosting(Long id) {
        return toResponse(findVisible(id));
    }

    /** 상세와 같은 이유로 같은 시점으로 읽는다. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CursorPage<RecruitmentPostingResponse, TimeCursor> getPostings(RecruitmentSearch search,
            TimeCursor cursor, int size) {
        LocalDateTime now = LocalDateTime.now();
        Set<String> regions = search.region() == null ? null : regionCatalog.matching(search.region());
        List<RecruitmentPosting> rows = postingRepository.search(search, regions, memberQueryService.findLeavingIds(),
                now, TimeCursor.orLatest(cursor), Limit.of(size + 1));
        return CursorPage.of(rows, size, p -> new TimeCursor(p.getCreatedAt(), p.getId()),
                page -> toResponses(page, now));
    }

    private List<RecruitmentPostingResponse> toResponses(List<RecruitmentPosting> postings, LocalDateTime now) {
        Set<Long> authorIds = postings.stream()
                .map(RecruitmentPosting::getAuthorId).collect(Collectors.toSet());
        Map<Long, MemberDisplay> authors = memberQueryService.findDisplaysByIds(authorIds);
        List<Long> postingIds = postings.stream().map(RecruitmentPosting::getId).toList();
        Map<Long, List<AttachmentResponse>> attachmentsByPostingId = attachmentsByPostingIds(postingIds);
        Map<Long, List<RecruitmentPartCount>> countsByPostingId = applicationRepository
                .countActiveByPart(postingIds).stream()
                .collect(Collectors.groupingBy(RecruitmentPartCount::postingId));
        return postings.stream().map(p -> RecruitmentPostingResponse.of(p, authors.get(p.getAuthorId()),
                regionCatalog.describe(p.getRegionCode()), now,
                countsByPostingId.getOrDefault(p.getId(), List.of()),
                attachmentsByPostingId.getOrDefault(p.getId(), List.of()))).toList();
    }

    @Transactional
    public RecruitmentPostingResponse editPosting(Long editorId, Long id,
            RecruitmentPostingRequest request) {
        RecruitmentPosting posting = lockActive(id);
        requireAuthor(posting, editorId);
        regionCatalog.requireSelectable(request.region(), posting.getRegionCode());
        RecruitmentDetails details = request.toDetails();
        requirePartsKeepable(posting, details.headcounts());
        posting.edit(details);
        attachTemporaryFiles(posting, editorId, request.attachmentIds());
        return toResponse(posting);
    }

    @Transactional
    public RecruitmentPostingResponse closePosting(Long requesterId, Long id) {
        RecruitmentPosting posting = lockActive(id);
        requireAuthor(posting, requesterId);
        posting.close();
        return toResponse(posting);
    }

    @Transactional
    public void deletePosting(Long requesterId, boolean requesterIsAdmin, Long id) {
        RecruitmentPosting posting = lockActive(id);
        if (!posting.getAuthorId().equals(requesterId) && !requesterIsAdmin) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        posting.delete();
    }

    /** 탈퇴가 확정된 작성자의 공고를 모두 마감한다. 회원을 잠근 뒤에 부른다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void closeAllBy(Long authorId) {
        postingRepository.findOpenByAuthorForUpdate(authorId).forEach(RecruitmentPosting::close);
    }

    /** 지원 목록에 함께 보여 줄 공고의 제목과 상태를 한 번에 읽는다. */
    @Transactional(readOnly = true)
    public Map<Long, PostingBrief> findBriefs(Set<Long> postingIds) {
        List<RecruitmentPosting> postings = postingRepository.findAllById(postingIds);
        Map<Long, MemberStanding> authors = memberQueryService.findStandings(
                postings.stream().map(RecruitmentPosting::getAuthorId).collect(Collectors.toSet()));
        return postings.stream().collect(Collectors.toMap(RecruitmentPosting::getId,
                posting -> toBrief(posting, authors.get(posting.getAuthorId()))));
    }

    private static PostingBrief toBrief(RecruitmentPosting posting, MemberStanding author) {
        if (posting.isDeleted()) {
            return new PostingBrief(null, PostingState.DELETED);
        }
        return new PostingBrief(posting.getTitle(), switch (author) {
            case ACTIVE -> PostingState.VISIBLE;
            case LEAVING -> PostingState.HIDDEN;
            case LEFT -> PostingState.ABANDONED;
        });
    }

    /** 볼 수 있는 공고. 지웠거나 작성자가 탈퇴를 신청했으면 없는 공고로 본다. */
    @Transactional(readOnly = true)
    public RecruitmentPosting findVisible(Long id) {
        return requireVisible(postingRepository.findByIdAndDeletedAtIsNull(id));
    }

    /** 지원하려면 작성자도 함께 잠가야 하므로, 공고를 잠그기 전에 작성자를 알아낸다. */
    @Transactional(readOnly = true)
    public Long findAuthorId(Long id) {
        return postingRepository.findAuthorId(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.RECRUITMENT_NOT_FOUND));
    }

    /** 공고를 지운 뒤에도 참여를 취소할 수 있으므로 삭제된 공고의 작성자도 찾는다. */
    @Transactional(readOnly = true)
    public Long findAuthorIdEvenIfDeleted(Long id) {
        return postingRepository.findAuthorIdEvenIfDeleted(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.RECRUITMENT_NOT_FOUND));
    }

    /** 볼 수 있는 공고를 잠근다. 작성자를 먼저 잠가야 그 사이 탈퇴를 신청하지 못한다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public RecruitmentPosting lockVisible(Long id) {
        return requireVisible(postingRepository.findActiveByIdForUpdate(id));
    }

    private RecruitmentPosting requireVisible(Optional<RecruitmentPosting> found) {
        return found.filter(posting -> memberQueryService.findStandings(Set.of(posting.getAuthorId()))
                        .get(posting.getAuthorId()) != MemberStanding.LEAVING)
                .orElseThrow(() -> new BusinessException(ErrorCode.RECRUITMENT_NOT_FOUND));
    }

    /**
     * 미삭제 공고를 커밋할 때까지 잠그고 읽는다. 공고와 지원을 바꾸는 일은 모두 이 잠금으로 시작해 한 공고에서
     * 차례로 처리된다. 그래야 동시에 수락해도 모집 인원을 넘지 않고, 지원이 들어오는 악기가 함께 빠지지 않는다.
     * 회원도 잠가야 하면 회원을 먼저 잠근다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public RecruitmentPosting lockActive(Long id) {
        return postingRepository.findActiveByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.RECRUITMENT_NOT_FOUND));
    }

    /** 삭제된 공고도 잠근다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public RecruitmentPosting lock(Long id) {
        return postingRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.RECRUITMENT_NOT_FOUND));
    }

    /** 살아 있는 지원이 있는 악기는 뺄 수 없고, 모집 인원을 확정 인원보다 줄일 수 없다. 공고를 잠근 뒤에 부른다. */
    private void requirePartsKeepable(RecruitmentPosting posting, Map<Instrument, Integer> headcounts) {
        for (RecruitmentPartCount count : applicationRepository.countActiveByPart(List.of(posting.getId()))) {
            if (!headcounts.containsKey(count.instrument())) {
                throw new BusinessException(ErrorCode.RECRUITMENT_PART_IN_USE);
            }
            Integer headcount = headcounts.get(count.instrument());
            if (headcount != null && headcount < count.accepted()) {
                throw new BusinessException(ErrorCode.RECRUITMENT_HEADCOUNT_TOO_SMALL);
            }
        }
    }

    private void requireAuthor(RecruitmentPosting posting, Long requesterId) {
        if (!posting.getAuthorId().equals(requesterId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
    }

    private RecruitmentPostingResponse toResponse(RecruitmentPosting posting) {
        MemberDisplay author = memberQueryService
                .findDisplaysByIds(Set.of(posting.getAuthorId()))
                .get(posting.getAuthorId());
        return RecruitmentPostingResponse.of(posting, author,
                regionCatalog.describe(posting.getRegionCode()), LocalDateTime.now(),
                applicationRepository.countActiveByPart(List.of(posting.getId())),
                attachmentsByPostingIds(List.of(posting.getId()))
                        .getOrDefault(posting.getId(), List.of()));
    }

    /** 새 첨부를 기존 첨부 뒤에 붙인다. */
    private void attachTemporaryFiles(RecruitmentPosting posting, Long authorId,
            List<Long> attachmentIds) {
        if (attachmentIds == null || attachmentIds.isEmpty()) {
            return;
        }
        List<RecruitmentPostingAttachment> existing = attachmentRepository
                .findByPostingIdOrderByDisplayOrder(posting.getId());
        int nextOrder = existing.isEmpty()
                ? 0
                : existing.get(existing.size() - 1).getDisplayOrder() + 1;
        List<FileMetadata> files = fileService.claimTemporaryFiles(attachmentIds, authorId,
                existing.size());
        List<RecruitmentPostingAttachment> attachments = new ArrayList<>();
        for (int index = 0; index < files.size(); index++) {
            attachments.add(RecruitmentPostingAttachment.create(posting, files.get(index),
                    nextOrder + index));
        }
        attachmentRepository.saveAll(attachments);
    }

    private Map<Long, List<AttachmentResponse>> attachmentsByPostingIds(List<Long> postingIds) {
        Map<Long, List<AttachmentResponse>> attachmentsByPostingId = new HashMap<>();
        for (RecruitmentPostingAttachment attachment : attachmentRepository
                .findByPostingIdInOrderByPostingIdAscDisplayOrderAsc(postingIds)) {
            attachmentsByPostingId.computeIfAbsent(attachment.getPosting().getId(), ignored -> new ArrayList<>())
                    .add(AttachmentResponse.of(attachment.getFileMetadata(),
                            fileService.getUrl(attachment.getFileMetadata().getStorageKey())));
        }
        return attachmentsByPostingId;
    }
}
