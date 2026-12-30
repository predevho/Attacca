package com.back.domain.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.global.storage.metadata.FileMetadataRepository;
import com.back.support.TestFiles;
import com.back.domain.member.dto.request.ChangePasswordRequest;
import com.back.domain.member.dto.request.LoginRequest;
import com.back.domain.member.dto.request.UpdateNicknameRequest;
import com.back.domain.member.dto.request.UpdateProfileRequest;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberConsentRepository;
import com.back.domain.member.repository.MemberRepository;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.support.LockWaits;
import com.back.support.TestWithdrawals;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/** 로그인과 프로필 저장이 비밀번호 변경·탈퇴·다른 가입 완료 요청과 겹칠 때. */
@SpringBootTest
@ActiveProfiles("test")
class LoginRaceTest {

    @Autowired MemberService memberService;
    @Autowired MemberPasswordService passwordService;
    @Autowired TestWithdrawals withdrawals;
    @Autowired MemberProfileService profileService;
    @Autowired FileMetadataRepository files;
    @Autowired MemberRepository members;
    @Autowired MemberConsentRepository consents;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired StringRedisTemplate redis;
    @Autowired TransactionTemplate transaction;
    @Autowired JdbcTemplate jdbc;

    private final ExecutorService executor = Executors.newFixedThreadPool(4);
    private String loginId;
    private Long memberId;

    @BeforeEach
    void setUp() {
        loginId = "r" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        memberId = members.save(Member.createLocal(
                loginId, passwordEncoder.encode("oldpassword"), loginId + "@test.com", loginId)).getId();
    }

    @AfterEach
    void shutDown() {
        executor.shutdownNow();
    }

    @Test
    void 비밀번호를_바꾸는_사이에_옛_비밀번호로_로그인하면_거절된다() throws Exception {
        Future<?> login = loginWhile(() -> passwordService.change(memberId,
                new ChangePasswordRequest("oldpassword", "newpassword"), null));

        assertLoginFailed(login);
        assertThat(sessionCount()).as("비밀번호를 바꾼 기기의 로그인만 남는다").isEqualTo(1);
        assertThat(memberService.login(new LoginRequest(loginId, "newpassword"), null).accessToken()).isNotBlank();
    }

    @Test
    void 탈퇴하는_사이에_로그인하면_거절된다() throws Exception {
        assertLoginFailed(loginWhile(() -> withdrawals.withdraw(memberId)));

        assertThat(sessionCount()).isZero();
    }

    @Test
    void 가입_완료를_동시에_눌러도_한_번만_처리한다() throws Exception {
        Long signingUp = members.save(Member.createSocial(loginId + "@social.com", loginId + "s")).getId();

        List<Future<Boolean>> results = IntStream.range(0, 4).mapToObj(i -> executor.submit(() -> {
            try {
                profileService.completeOnboarding(signingUp,
                        new UpdateNicknameRequest("n" + i + loginId, true, true), null);
                return true;
            } catch (BusinessException e) {
                assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REVOKED_TOKEN);
                return false;
            }
        })).toList();

        int completed = 0;
        for (Future<Boolean> result : results) {
            completed += result.get() ? 1 : 0;
        }
        assertThat(completed).isEqualTo(1);
        assertThat(consents.findByMemberIdOrderByAgreedAtDesc(signingUp)).hasSize(2);
        assertThat(redis.opsForSet().size("auth:session:member:" + signingUp)).isEqualTo(1);
    }

    @Test
    void 비밀번호를_바꾸는_사이에_닉네임을_바꿔도_옛_비밀번호로_되돌아가지_않는다() throws Exception {
        during(() -> passwordService.change(memberId,
                        new ChangePasswordRequest("oldpassword", "newpassword"), null),
                () -> profileService.updateNickname(memberId, nickname())).get();

        Member saved = members.findById(memberId).orElseThrow();
        assertThat(saved.getNickname()).isEqualTo("n" + loginId);
        assertThat(passwordEncoder.matches("newpassword", saved.getPassword())).isTrue();
    }

    @Test
    void 탈퇴하는_사이에_저장한_닉네임과_소개와_사진은_남지_않는다() throws Exception {
        profileService.updateMyProfile(memberId, new UpdateProfileRequest(List.of(), "옛 소개"));
        Long photo = files.save(TestFiles.temporaryPng("files/" + loginId, memberId)).getId();
        List<Runnable> writes = List.of(
                () -> profileService.updateNickname(memberId, nickname()),
                () -> profileService.updateMyProfile(memberId, new UpdateProfileRequest(List.of(), "새 소개")),
                () -> profileService.updateProfileImage(memberId, photo));

        List<Future<?>> results = transaction.execute(status -> {
            withdrawals.withdraw(memberId);
            List<Future<?>> waiting = writes.stream().<Future<?>>map(executor::submit).toList();
            awaitLock(writes.size());
            return waiting;
        });

        for (Future<?> result : results) {
            assertThatThrownBy(result::get).cause()
                    .extracting("errorCode").isEqualTo(ErrorCode.MEMBER_NOT_FOUND);
        }
        Member saved = members.findById(memberId).orElseThrow();
        assertThat(saved.isWithdrawn()).isTrue();
        assertThat(saved.getNickname()).startsWith("탈퇴한회원_");
        assertThat(saved.getPassword()).isNull();
        assertThat(jdbc.queryForMap("select bio, profile_image_key from member_profile where member_id = ?",
                memberId).values()).containsOnlyNulls();
        assertThat(files.findById(photo).orElseThrow().isTemporary()).isTrue();
    }

    private UpdateNicknameRequest nickname() {
        return new UpdateNicknameRequest("n" + loginId, true, true);
    }

    /** {@code change}가 커밋하기 전에 옛 비밀번호 확인을 마친 로그인이 회원 행을 기다리게 한다. */
    private Future<?> loginWhile(Runnable change) {
        return during(change, () -> memberService.login(new LoginRequest(loginId, "oldpassword"), null));
    }

    /** {@code change}가 커밋하기 전에 {@code other}가 시작해 회원 행을 기다리게 한다. */
    private Future<?> during(Runnable change, Runnable other) {
        return transaction.execute(status -> {
            change.run();
            Future<?> waiting = executor.submit(other);
            awaitLock(1);
            return waiting;
        });
    }

    private void awaitLock(int count) {
        try {
            LockWaits.await(jdbc, count);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private void assertLoginFailed(Future<?> login) {
        assertThatThrownBy(login::get).isInstanceOf(ExecutionException.class)
                .cause().extracting("errorCode").isEqualTo(ErrorCode.LOGIN_FAILED);
    }

    private Long sessionCount() {
        return redis.opsForSet().size("auth:session:member:" + memberId);
    }
}
