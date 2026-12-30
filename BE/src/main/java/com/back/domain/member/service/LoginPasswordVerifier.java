package com.back.domain.member.service;

import com.back.domain.member.entity.Member;
import com.back.domain.member.entity.MemberIdentity;
import com.back.domain.member.repository.MemberRepository;
import com.back.global.security.PasswordAttempts;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** 로그인할 때의 비밀번호 확인. 아이디로 로그인할 때와 소셜 계정을 연결할 때 함께 쓰고, 틀린 횟수도 함께 센다. */
@Component
@RequiredArgsConstructor
public class LoginPasswordVerifier {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordAttempts attempts;

    /**
     * 맞으면 회원 행을 잠가 돌려준다. 트랜잭션 안에서 불러야 한다.
     *
     * @return 아이디가 없거나 비밀번호가 없는 회원이거나 틀렸으면 빈 값. 셋을 구분하지 않는다
     */
    public Optional<Member> verify(String rawLoginId, String password) {
        String loginId = MemberIdentity.loginId(rawLoginId);
        // 비밀번호를 확인하는 사이에 바뀌었거나 탈퇴했으면 받지 않는다. 이 확인이 없으면 비밀번호를 바꿔
        // 모든 기기를 끊은 직후에 옛 비밀번호로 만든 로그인이 살아남는다. 느린 해시 계산은 잠그기 전에 끝낸다.
        return attempts.check(target(loginId), () -> memberRepository.findCredential(loginId)
                .filter(found -> found.password() != null && passwordEncoder.matches(password, found.password()))
                .flatMap(found -> memberRepository.findByIdForUpdate(found.memberId())
                        .filter(current -> !current.isWithdrawn()
                                && found.password().equals(current.getPassword()))));
    }

    /** 비밀번호를 새로 정했으면 틀린 횟수를 지운다. */
    public void clearFailures(Member member) {
        attempts.clear(target(member.getLoginId()));
        attempts.clear(changeTarget(member.getId()));
    }

    private static String target(String loginId) {
        return "login:" + loginId;
    }

    /** 비밀번호 변경은 로그인과 따로 센다. 여기서 틀렸다고 다른 기기의 로그인까지 막히면 안 된다. */
    static String changeTarget(Long memberId) {
        return "change:" + memberId;
    }
}
