package com.back.domain.chat.service;

import com.back.domain.block.service.BlockListener;
import com.back.domain.block.service.BlockQueryService;
import com.back.domain.chat.dto.response.ChatInvitationResponse;
import com.back.domain.chat.entity.ChatInvitation;
import com.back.domain.chat.entity.ChatParticipant;
import com.back.domain.chat.entity.ChatRoom;
import com.back.domain.chat.repository.ChatInvitationRepository;
import com.back.domain.chat.repository.ChatParticipantRepository;
import com.back.domain.chat.repository.ChatRoomRepository;
import com.back.domain.member.service.MemberLocks;
import com.back.domain.member.service.MemberQueryService;
import com.back.domain.recruitment.service.RecruitmentRelations;
import com.back.global.common.CursorPage;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 단체방에 사람을 부른다. 아는 사이면 바로 참여하고, 모르는 사이면 수락해야 참여한다. (DOMAIN-CHAT-STATUTE §4.4)
 *
 * <p>늘 회원(번호 순서), 방, 초대 순서로 잠근다. 두 회원을 잠그고 있으면 차단, 탈퇴 신청, 1:1 수락과 겹치지 않는다.
 */
@Service
@RequiredArgsConstructor
public class GroupInvitationService implements BlockListener {

    private final ChatRoomRepository roomRepository;
    private final ChatParticipantRepository participantRepository;
    private final ChatInvitationRepository invitationRepository;
    private final MemberLocks memberLocks;
    private final MemberQueryService memberQueryService;
    private final BlockQueryService blockQueryService;
    private final RecruitmentRelations recruitmentRelations;
    private final ChatRoomViews views;

    /** 방을 잠그기 전에 부르는 사람과 불리는 사람을 모두 잠근다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockMembers(Long inviterId, Collection<Long> memberIds) {
        Set<Long> all = new HashSet<>(memberIds);
        all.add(inviterId);
        memberLocks.lockAll(all);
        memberLocks.lockActive(inviterId);
    }

    /**
     * 회원과 방을 잠근 뒤에 부른다. 부를 수 없는 회원이 한 명이라도 있으면 아무도 부르지 않는다.
     * 이미 거절한 회원을 모르는 사람이 다시 불러도 성공한 것처럼 끝난다. 거절한 것을 알리지 않기 위해서다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void invite(Long roomId, Long inviterId, Collection<Long> memberIds) {
        List<Long> newcomers = memberIds.stream().distinct()
                .filter(id -> !participantRepository.existsByRoomIdAndMemberIdAndLeftAtIsNull(roomId, id)).toList();
        if (blockQueryService.isBlockedWithAny(inviterId, newcomers)
                || !newcomers.stream().allMatch(memberLocks::tryLockActive)) {
            throw new BusinessException(ErrorCode.CHAT_INVITE_NOT_ALLOWED);
        }
        LocalDateTime now = LocalDateTime.now();
        for (Long memberId : newcomers) {
            if (isAcquainted(inviterId, memberId)) {
                invitationRepository.deleteOf(roomId, memberId);
                join(roomId, memberId);
            } else {
                invitationRepository.inviteIfAbsent(roomId, memberId, inviterId, now);
            }
        }
    }

    /** 1:1 대화를 수락한 사이거나 모집으로 이어진 사이. */
    private boolean isAcquainted(Long memberId, Long otherId) {
        return roomRepository.existsOpenDirect(ChatRoom.directKey(memberId, otherId))
                || recruitmentRelations.areAuthorAndApplicant(memberId, otherId);
    }

    /** 화면에서 본 그 초대를 수락한다. 응답을 잃어 다시 눌러도 이미 참여했으면 성공이다. */
    @Transactional
    public void accept(Long memberId, Long roomId, Long invitationId) {
        Long inviterId = invitationRepository.findPendingInviter(invitationId, roomId, memberId).orElse(null);
        if (inviterId == null) {
            requireJoined(memberId, roomId);
            return;
        }
        memberLocks.lockAll(Set.of(memberId, inviterId));
        memberLocks.lockActive(memberId);
        roomRepository.findByIdForUpdate(roomId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CHAT_INVITATION_NOT_FOUND));
        // 기다리는 사이 거두거나, 거절하거나, 다른 탭에서 먼저 수락했을 수 있다.
        if (!memberLocks.tryLockActive(inviterId)
                || invitationRepository.takePending(invitationId) == 0) {
            requireJoined(memberId, roomId);
            return;
        }
        join(roomId, memberId);
    }

    private void requireJoined(Long memberId, Long roomId) {
        if (!participantRepository.existsByRoomIdAndMemberIdAndLeftAtIsNull(roomId, memberId)) {
            throw new BusinessException(ErrorCode.CHAT_INVITATION_NOT_FOUND);
        }
    }

    /** 거절한다. 이미 거둔 초대여도 결과는 같으므로 오류로 보지 않는다. */
    @Transactional
    public void decline(Long memberId, Long roomId, Long invitationId) {
        invitationRepository.decline(invitationId, roomId, memberId);
    }

    /** 방을 나간 사람이 보낸 초대를 거둔다. 거절한 초대도 함께 감춰야 거절했는지 알 수 없다. 방을 잠근 뒤에 부른다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void withdrawAllBy(Long inviterId, Long roomId) {
        invitationRepository.withdrawPendingBy(roomId, inviterId);
        invitationRepository.hideDeclinedBy(roomId, inviterId);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CursorPage<ChatInvitationResponse, Long> getInvitations(Long memberId, Long cursor, int size) {
        List<ChatInvitation> rows = invitationRepository.findPending(memberId, memberQueryService.findLeavingIds(),
                cursor == null ? Long.MAX_VALUE : cursor, Limit.of(size + 1));
        return CursorPage.of(rows, size, ChatInvitation::getId, page -> views.invitations(memberId, page));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public long countInvitations(Long memberId) {
        return invitationRepository.countPending(memberId, memberQueryService.findLeavingIds());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void onBlocked(Long blockerId, Long blockedId) {
        invitationRepository.declineBetween(blockerId, blockedId);
    }

    /** 탈퇴가 확정된 회원의 초대를 지운다. 부르는 쪽이 그 회원을 잠그고 있어야 한다. */
    @Transactional
    public void eraseFor(Long memberId) {
        invitationRepository.deleteAllOf(memberId);
        invitationRepository.hideAllDeclinedBy(memberId);
    }

    private void join(Long roomId, Long memberId) {
        participantRepository.findByRoomIdAndMemberId(roomId, memberId).ifPresentOrElse(
                ChatParticipant::rejoin,
                () -> participantRepository.save(ChatParticipant.join(roomId, memberId)));
    }
}
