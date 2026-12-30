package com.back.domain.member.service;

import com.back.domain.member.dto.MemberStanding;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원에게 소식을 보내도 되는지와 어디로 보낼지.
 *
 * <p>{@code MemberQueryService}는 인증 도메인을 쓰고 인증 도메인은 알림을 쓰므로, 알림이 부를 것은 여기에 따로 둔다.
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberContacts {

    private final MemberRepository memberRepository;

    /** 없는 회원은 탈퇴한 것으로 본다. */
    public MemberStanding standingOf(Long memberId) {
        return memberRepository.findById(memberId).map(MemberQueryService::standingOf).orElse(MemberStanding.LEFT);
    }

    /** 메일을 보낼 주소. 탈퇴했거나 신청한 회원, 이메일이 없는 회원에게는 보내지 않는다. */
    public Optional<String> findEmail(Long memberId) {
        return memberRepository.findById(memberId).filter(Member::isActive).map(Member::getEmail);
    }
}
