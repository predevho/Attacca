package com.back.domain.member.repository;

import com.back.domain.member.entity.Member;
import com.back.global.security.Sha256;
import java.time.LocalDateTime;

/**
 * 이메일의 주인.
 *
 * @param password 해시. 소셜 전용 회원이면 null
 * @param withdrawalRequestedAt 탈퇴를 신청한 시각. 신청하지 않았으면 null
 */
public record EmailOwner(Long memberId, String loginId, String password, LocalDateTime withdrawalRequestedAt) {

    public static EmailOwner of(Member member) {
        return new EmailOwner(member.getId(), member.getLoginId(), member.getPassword(),
                member.getWithdrawalRequestedAt());
    }

    /** 탈퇴를 취소할 수 있는 기간이 지났는가. 곧 개인정보를 지우므로 이미 탈퇴한 것으로 본다. */
    public boolean isWithdrawalDue(LocalDateTime now) {
        return withdrawalRequestedAt != null && !now.isBefore(withdrawalRequestedAt.plus(Member.WITHDRAWAL_GRACE));
    }

    public boolean hasPassword() {
        return password != null;
    }

    /** 회원과 지금 비밀번호를 가리키는 값. 비밀번호가 바뀌면 달라져 그 전에 받은 재설정 코드를 못 쓰게 한다. */
    public String version() {
        return memberId + ":" + Sha256.hex(password);
    }
}
