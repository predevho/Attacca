package com.back.support;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.global.security.token.TokenIssuer;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 실제 로그인과 같은 방법으로 세션을 만들고 access를 준다. 권한은 저장된 회원의 것을 따른다. */
@Component
@RequiredArgsConstructor
public class TestLogin {

    private final TokenIssuer tokenIssuer;
    private final MemberRepository memberRepository;

    public String accessToken(Long memberId) {
        return tokenIssuer.issue(memberId, null).accessToken();
    }

    /** 새 어드민을 만들어 로그인한다. */
    public String adminToken() {
        String id = "admin" + UUID.randomUUID().toString().substring(0, 8);
        Member admin = Member.createLocal(id, "pw", id + "@test.com", id);
        admin.promoteToAdmin();
        return accessToken(memberRepository.save(admin).getId());
    }
}
