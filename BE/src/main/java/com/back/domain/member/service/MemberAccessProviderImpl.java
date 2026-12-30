package com.back.domain.member.service;

import com.back.domain.member.repository.MemberRepository;
import com.back.global.security.MemberAccess;
import com.back.global.security.MemberAccessProvider;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** {@link MemberAccessProvider} 구현. 모든 요청에서 불리므로 필요한 두 값만 읽는다. */
@Service
@RequiredArgsConstructor
public class MemberAccessProviderImpl implements MemberAccessProvider {

    private final MemberRepository memberRepository;

    @Override
    @Transactional(readOnly = true)
    public Optional<MemberAccess> findActive(Long memberId) {
        return memberRepository.findActiveAccess(memberId);
    }
}
