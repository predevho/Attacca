package com.back.domain.member.entity;

import com.back.global.common.BaseEntity;
import com.back.global.security.Role;
import com.back.global.security.Sha256;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;

/**
 * 회원 엔티티. 자체 로그인(loginId+password)과 소셜 로그인이 하나의 회원으로 수렴한다.
 * loginId/password 는 소셜 전용 회원에서는 null 이며, email/nickname 은 전원 필수.
 *
 * <p>바뀐 열만 저장한다({@code @DynamicUpdate}). 모든 열을 저장하면 잠그지 않고 읽은 쪽(어드민 부트스트랩)이
 * 그 사이 바뀐 비밀번호를 옛 값으로 되돌릴 수 있다.
 */
@Entity
@DynamicUpdate
@Table(name = "member")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member extends BaseEntity {

    /** 탈퇴를 신청하고 취소할 수 있는 기간. */
    public static final Duration WITHDRAWAL_GRACE = Duration.ofDays(7);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 자체 로그인 아이디. 소셜 전용 회원은 null. */
    @Column(unique = true)
    private String loginId;

    /** 해시된 비밀번호. 소셜 전용 회원은 null. 평문 저장 금지. */
    private String password;

    /** 인증메일 발송·연락용. 소셜 로그인 때 이미 가입한 사람인지 가려낸다. 전원 필수. */
    @Column(nullable = false, unique = true)
    private String email;

    /** 웹 내 활동 표시명. */
    @Column(nullable = false, unique = true)
    private String nickname;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    /** 신규 소셜 회원은 닉네임과 필수 약관을 확정한 뒤에만 일반 기능을 쓸 수 있다. */
    @Column(name = "onboarding_complete", nullable = false)
    private boolean onboardingComplete;

    /** 탈퇴가 확정돼 개인정보를 지운 시각. (DOMAIN-MEMBER-STATUTE §3.6) */
    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    /** 탈퇴를 신청한 시각. 7일 안에 로그인하면 취소할 수 있고, 지나면 개인정보를 지운다. */
    @Column(name = "withdrawal_requested_at")
    private LocalDateTime withdrawalRequestedAt;

    /** 탈퇴 신청 번호. 취소하고 다시 신청했을 때 앞 신청의 취소 티켓을 가려낸다. */
    @Column(name = "withdrawal_id")
    private String withdrawalId;

    private Member(String loginId, String password, String email, String nickname, Role role,
            boolean onboardingComplete) {
        this.loginId = loginId;
        this.password = password;
        this.email = email;
        this.nickname = nickname;
        this.role = role;
        this.onboardingComplete = onboardingComplete;
    }

    /** 자체 가입 회원 생성. encodedPassword = 이미 해시된 비밀번호. */
    public static Member createLocal(String loginId, String encodedPassword, String email, String nickname) {
        return new Member(loginId, encodedPassword, email, nickname, Role.USER, true);
    }

    /** 소셜 전용 회원 생성. loginId/password 없음. */
    public static Member createSocial(String email, String nickname) {
        return new Member(null, null, email, nickname, Role.USER, false);
    }

    /**
     * 비밀번호를 바꾼다. 이미 해시된 값을 받는다 — 엔티티는 인코더를 모른다.
     * (DOMAIN-MEMBER-STATUTE §3.5)
     */
    public void changePassword(String encodedPassword) {
        this.password = encodedPassword;
    }

    /**
     * 어드민으로 올린다. (DOMAIN-MEMBER-STATUTE §4.1)
     *
     * <p>내리는 짝은 일부러 두지 않았다. 부트스트랩은 올리기만 하고,
     * 회수는 사람이 판단해서 할 일이다.
     */
    public void promoteToAdmin() {
        this.role = Role.ADMIN;
    }

    /**
     * 탈퇴를 확정한다. 개인 식별 정보를 지우거나 알아볼 수 없게 바꾼다. 되돌릴 수 없다.
     *
     * <p>email/nickname 은 유니크 제약이 있어 비울 수 없으므로 익명 값으로 바꾼다.
     * 이메일 도메인 {@code .invalid} 는 RFC 2606이 이 용도로 예약한 것이라
     * 실수로도 발송되지 않는다.
     *
     * <p>행 자체는 남긴다 — 이 회원이 쓴 글의 작성자 참조가 끊기면 남의 글타래가 무너진다.
     */
    public void erase() {
        this.loginId = null;
        this.password = null;
        this.email = "deleted-" + UUID.randomUUID().toString().replace("-", "") + "@attacca.invalid";
        this.nickname = "탈퇴한회원_" + UUID.randomUUID().toString().replace("-", "");
        this.deletedAt = LocalDateTime.now();
        cancelWithdrawal();
    }

    public void requestWithdrawal(LocalDateTime now) {
        this.withdrawalRequestedAt = now;
        this.withdrawalId = UUID.randomUUID().toString();
    }

    public void cancelWithdrawal() {
        this.withdrawalRequestedAt = null;
        this.withdrawalId = null;
    }

    public boolean isWithdrawalRequested() {
        return withdrawalRequestedAt != null;
    }

    /** 이 시각 전까지 탈퇴를 취소할 수 있다. */
    public LocalDateTime withdrawalDeadline() {
        return withdrawalRequestedAt.plus(WITHDRAWAL_GRACE);
    }

    /** 탈퇴를 신청했고 취소할 수 있는 기간이 지났는가. */
    public boolean isWithdrawalDue(LocalDateTime now) {
        return isWithdrawalRequested() && !now.isBefore(withdrawalDeadline());
    }

    /** 지금 서비스를 쓸 수 있는가. 탈퇴를 신청했으면 취소하기 전까지 쓸 수 없다. */
    public boolean isActive() {
        return !isWithdrawn() && !isWithdrawalRequested();
    }

    /** 지금 비밀번호를 가리키는 값. 비밀번호가 바뀌면 달라진다. 비밀번호가 없으면 비어 있다. */
    public String passwordVersion() {
        return password == null ? "" : Sha256.hex(password);
    }

    public String displayNickname() {
        return isWithdrawn() ? "탈퇴한회원" : nickname;
    }

    public boolean isWithdrawn() {
        return deletedAt != null;
    }

    /** 회원 본인의 닉네임을 변경한다. 유효성·중복 검사는 서비스가 담당한다. */
    public void changeNickname(String nickname) {
        this.nickname = nickname;
    }

    /** 소셜 가입 진행 중인 회원이 닉네임과 필수 동의를 확정하면 일반 회원이 된다. */
    public void completeOnboarding() {
        this.onboardingComplete = true;
    }
}
