package com.back.domain.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;

import java.util.UUID;
import com.back.support.TestFiles;
import com.back.domain.member.entity.Member;
import com.back.domain.member.entity.MemberProfile;
import com.back.domain.member.entity.OAuthProvider;
import com.back.domain.member.entity.SocialAccount;
import com.back.domain.member.repository.MemberProfileRepository;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.repository.SocialAccountRepository;
import com.back.global.security.session.SessionStore;
import com.back.global.storage.adapter.FileStorage;
import com.back.global.storage.cleanup.TemporaryAttachmentCleaner;
import com.back.global.storage.metadata.FileMetadataRepository;
import com.back.support.TestWithdrawals;
import java.time.LocalDateTime;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

/** 실제 커밋과 롤백을 확인하므로 테스트 트랜잭션을 쓰지 않고 만든 데이터를 직접 지운다. */
@SpringBootTest
@ActiveProfiles("test")
class MemberWithdrawTransactionTest {

    @Autowired TestWithdrawals withdrawals;
    @Autowired MemberQueryService queries;
    @Autowired MemberProfileService identities;
    @Autowired MemberRepository members;
    @Autowired MemberProfileRepository profiles;
    @Autowired SocialAccountRepository accounts;
    @Autowired FileMetadataRepository metadata;
    @Autowired TemporaryAttachmentCleaner cleaner;
    @Autowired TransactionTemplate transaction;
    @MockitoBean SessionStore sessions;
    @MockitoBean FileStorage storage;

    private Long id;
    private Long otherId;
    private String key;

    @BeforeEach
    void setUp() {
        Member member = members.save(Member.createLocal("withdraw01", "hash", "first@example.com", "첫회원"));
        id = member.getId();
        accounts.save(SocialAccount.create(member, OAuthProvider.KAKAO, "withdraw-" + id));
        otherId = members.save(Member.createLocal("withdraw02", "hash", "second@example.com", "탈퇴한회원_기존")).getId();
    }

    private void addPhoto() {
        key = metadata.save(TestFiles.attached("files/" + UUID.randomUUID(), "photo.png", "image/png", 3L, id))
                .getStorageKey();
        MemberProfile profile = MemberProfile.create(members.findById(id).orElseThrow());
        profile.changeImage(key);
        profile.updateInfo(Set.of(), "소개");
        profiles.save(profile);
        assertPhotoExists();
    }

    private void assertPhotoExists() {
        assertThat(metadata.findByStorageKey(key)).isPresent();
    }

    @AfterEach
    void cleanUp() {
        if (key != null) {
            metadata.findByStorageKey(key).ifPresent(metadata::delete);
        }
        transaction.executeWithoutResult(status -> {
            accounts.deleteByMemberId(id);
            profiles.findByMemberId(id).ifPresent(profiles::delete);
            members.deleteById(id);
            members.deleteById(otherId);
        });
    }

    @Test
    void 사진이_없는_회원들이_차례로_탈퇴해도_충돌하지_않는다() {
        withdrawals.withdraw(id);
        withdrawals.withdraw(otherId);
        Member first = members.findById(id).orElseThrow();
        Member second = members.findById(otherId).orElseThrow();
        assertThat(first.isWithdrawn()).isTrue();
        assertThat(second.isWithdrawn()).isTrue();
        assertThat(first.getNickname()).isNotEqualTo(second.getNickname());
        assertThat(first.getEmail()).isNotEqualTo(second.getEmail());
    }

    @Test
    void 탈퇴한_회원만_탈퇴한회원으로_표시되고_검색에서_빠진다() {
        withdrawals.withdraw(id);
        var displays = queries.findDisplaysByIds(Set.of(id, otherId));
        assertThat(displays.get(id).nickname()).isEqualTo("탈퇴한회원");
        assertThat(displays.get(otherId).nickname()).isEqualTo("탈퇴한회원_기존");
        assertThat(identities.getMyIdentity(id).nickname()).isEqualTo("탈퇴한회원");
        assertThat(queries.searchDisplaysByNickname("탈퇴한회원", -1L, 10))
                .containsExactly(displays.get(otherId));
    }

    @Test
    void 세션_철회가_실패하면_회원정보와_사진이_모두_그대로_남는다() {
        addPhoto();
        doThrow(new IllegalStateException("session failure")).when(sessions).revokeAll(id);
        assertThatThrownBy(() -> withdrawals.withdraw(id))
                .isInstanceOf(IllegalStateException.class).hasMessage("session failure");
        Member member = members.findById(id).orElseThrow();
        assertThat(member.isWithdrawn()).isFalse();
        assertThat(member.getLoginId()).isEqualTo("withdraw01");
        assertThat(member.getPassword()).isEqualTo("hash");
        assertThat(member.getEmail()).isEqualTo("first@example.com");
        assertThat(member.getNickname()).isEqualTo("첫회원");
        assertThat(accounts.findByProviderAndProviderUserId(OAuthProvider.KAKAO, "withdraw-" + id)).isPresent();
        MemberProfile profile = profiles.findByMemberId(id).orElseThrow();
        assertThat(profile.getProfileImageKey()).isEqualTo(key);
        assertThat(profile.getBio()).isEqualTo("소개");
        cleanFiles();
        assertPhotoExists();
    }

    @Test
    void 사진은_탈퇴가_커밋된_뒤에만_지워진다() {
        addPhoto();
        transaction.executeWithoutResult(status -> {
            withdrawals.withdraw(id);
            assertPhotoExists();
        });
        verify(storage, never()).delete(key);
        cleanFiles();
        assertThat(members.findById(id).orElseThrow().isWithdrawn()).isTrue();
        assertThat(accounts.findByProviderAndProviderUserId(OAuthProvider.KAKAO, "withdraw-" + id)).isEmpty();
        assertThat(profiles.findByMemberId(id).orElseThrow().getProfileImageKey()).isNull();
        verify(storage).delete(key);
        assertThat(metadata.findByStorageKey(key)).isEmpty();
    }

    @Test
    void 사진_삭제가_실패해도_탈퇴는_유지되고_다음_정리에서_다시_지운다() {
        addPhoto();
        doThrow(new IllegalStateException("storage failure")).when(storage).delete(key);
        withdrawals.withdraw(id);
        cleanFiles();
        assertThat(members.findById(id).orElseThrow().isWithdrawn()).isTrue();
        assertThat(profiles.findByMemberId(id).orElseThrow().getProfileImageKey()).isNull();
        assertPhotoExists();

        doNothing().when(storage).delete(key);
        cleanFiles();
        verify(storage, times(2)).delete(key);
        assertThat(metadata.findByStorageKey(key)).isEmpty();
    }

    private void cleanFiles() {
        cleaner.deleteExpired(LocalDateTime.now().minusDays(1), LocalDateTime.now().plusMinutes(1));
    }
}
