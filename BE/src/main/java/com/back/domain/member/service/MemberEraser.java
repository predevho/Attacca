package com.back.domain.member.service;

import com.back.domain.block.service.BlockService;
import com.back.domain.chat.service.DirectRoomService;
import com.back.domain.chat.service.GroupInvitationService;
import com.back.domain.follow.service.FollowService;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberProfileRepository;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.repository.SocialAccountRepository;
import com.back.domain.notification.service.NotificationRecorder;
import com.back.domain.recruitment.service.RecruitmentPostingService;
import com.back.domain.report.service.ReportService;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import com.back.global.security.session.SessionStore;
import com.back.global.storage.FileService;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 탈퇴를 확정하고 개인정보를 지운다. 되돌릴 수 없다. (DOMAIN-MEMBER-STATUTE §3.6)
 *
 * <p><b>사람은 지우고 글은 남긴다.</b> 작성물까지 지우면 남의 글타래가 무너진다.
 * 작성자 표시는 "탈퇴한회원"이 된다.
 *
 * <p>동의 이력({@code member_consent})은 남긴다 — 개인 식별 정보가 없고,
 * "동의를 받았는가"에 답하려면 사람이 사라진 뒤에도 필요하다.
 */
@Service
@RequiredArgsConstructor
public class MemberEraser {

    private final MemberRepository memberRepository;
    private final MemberProfileRepository profileRepository;
    private final SocialAccountRepository socialAccountRepository;
    private final VerifiedPerformerService verifiedPerformerService;
    private final RecruitmentPostingService recruitmentPostingService;
    private final NotificationRecorder notificationRecorder;
    private final ReportService reportService;
    private final FollowService followService;
    private final BlockService blockService;
    private final DirectRoomService directRoomService;
    private final GroupInvitationService groupInvitationService;
    private final SessionStore sessionStore;
    private final FileService fileService;

    /**
     * @param cutoff 이 시각까지 신청한 회원만 지운다
     * @return 지웠으면 true. 그 사이 취소했거나 다른 서버가 먼저 지웠으면 false
     */
    @Transactional
    public boolean erase(Long memberId, LocalDateTime cutoff) {
        Member member = memberRepository.findByIdForUpdate(memberId)
                .filter(found -> found.isWithdrawalRequested() && !found.getWithdrawalRequestedAt().isAfter(cutoff))
                .orElse(null);
        if (member == null) {
            return false;
        }

        // 파일 삭제는 롤백할 수 없으므로 지울 것으로 표시만 한다. 실패해도 정리 작업이 다시 지운다.
        profileRepository.findByMemberId(memberId).ifPresent(profile -> {
            String key = profile.getProfileImageKey();
            profile.clearForWithdrawal();
            if (key != null) {
                fileService.deleteLater(key);
            }
        });

        // 소셜 연결을 끊는다. 남겨 두면 카카오로 다시 로그인할 때
        // 탈퇴한 회원에 그대로 붙어 되살아난다.
        socialAccountRepository.deleteByMemberId(memberId);

        verifiedPerformerService.eraseFor(memberId);
        recruitmentPostingService.closeAllBy(memberId);
        notificationRecorder.eraseFor(memberId);
        reportService.eraseFor(memberId);
        followService.eraseFor(memberId);
        blockService.eraseFor(memberId);
        directRoomService.eraseFor(memberId);
        groupInvitationService.eraseFor(memberId);
        member.erase();
        memberRepository.flush();

        // 신청할 때 이미 끊었다. 혹시 남은 것이 있으면 여기서 끝낸다.
        sessionStore.revokeAll(memberId);
        return true;
    }
}
