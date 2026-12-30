package com.back.domain.member.service;

import com.back.domain.member.repository.MemberRepository;
import com.back.domain.verifiedperformer.service.NicknameReservations;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 닉네임을 차지하는 유일한 길. 가입, 변경, 변경 신청, 신청 승인이 모두 여기를 지난다.
 *
 * <p>한 이름이 회원과 심사 중인 신청 두 테이블에 있을 수 있어 유니크 제약만으로는 막지 못한다.
 * 그래서 이름을 커밋할 때까지 잠그고 두 곳을 모두 확인한다. 회원 행을 잠글 것이면 <b>회원 행을 먼저</b> 잠근다.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class MemberNicknames {

    /** 아직 회원이 아닌 사람. 회원 번호는 1부터라 겹치지 않는다. */
    private static final Long NOBODY = 0L;

    private final MemberRepository memberRepository;
    private final NicknameReservations reservations;

    /** 가입하는 사람이 쓸 이름을 차지한다. */
    public void claim(String nickname) {
        claim(nickname, NOBODY);
    }

    /** 이 회원이 쓸 이름을 차지한다. 자기 이름의 대소문자만 바꾸는 것은 겹치는 것이 아니다. */
    public void claim(String nickname, Long memberId) {
        memberRepository.lockNickname(nickname);
        // 잠근 뒤에 새로 조회해야 앞사람이 방금 커밋한 이름이 보인다.
        if (memberRepository.existsByNickname(nickname, memberId)
                || reservations.isReservedByOther(nickname, memberId)) {
            throw new BusinessException(ErrorCode.NICKNAME_ALREADY_EXISTS);
        }
    }

    /** 승인된 이름으로 바꾼다. 회원 행은 부르는 쪽이 이미 잠갔다. */
    public void change(Long memberId, String nickname) {
        claim(nickname, memberId);
        memberRepository.findByIdForUpdate(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND))
                .changeNickname(nickname);
    }
}
