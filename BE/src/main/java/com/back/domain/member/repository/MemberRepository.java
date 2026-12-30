package com.back.domain.member.repository;

import com.back.domain.member.entity.Member;
import com.back.domain.member.entity.MemberIdentity;
import com.back.global.security.MemberAccess;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberRepository extends JpaRepository<Member, Long> {

    /**
     * 닉네임 부분 일치 검색(대소문자 무시). 가입을 마치지 않았거나, 탈퇴했거나, 신청한 회원과 본인은 빼고 닉네임 오름차순.
     *
     * <p>접두 일치가 아니라 부분 일치인 이유: "정하윤"을 "하윤"으로 찾을 수 있어야 한다.
     * {@code q}의 %, _, ! 는 앞에 !를 붙여 넘긴다. 그대로 두면 "_"가 아무 글자나 뜻한다.
     * 제외를 서비스가 아니라 쿼리에서 하는 이유: 나중에 걸러내면 size 만큼 채우지 못한다.
     */
    @Query("select m from Member m "
            + "where m.deletedAt is null and m.withdrawalRequestedAt is null "
            + "and m.onboardingComplete = true and m.id <> :excludeId "
            + "and lower(m.nickname) like lower(concat('%', :q, '%')) escape '!' "
            + "order by lower(m.nickname), m.id")
    List<Member> searchByNickname(@Param("q") String q, @Param("excludeId") Long excludeId,
            Pageable pageable);

    boolean existsByLoginId(String loginId);

    /** {@code email}은 {@link MemberIdentity#email}로 맞춘 값이어야 한다. */
    boolean existsByEmail(String email);

    /** 이 회원 말고 누가 쓰는 닉네임인가. 대소문자만 달라도 같은 것으로 본다. 유니크 인덱스와 기준이 같다. */
    @Query("select count(m) > 0 from Member m where lower(m.nickname) = lower(:nickname) and m.id <> :exceptId")
    boolean existsByNickname(@Param("nickname") String nickname, @Param("exceptId") Long exceptId);

    /**
     * 이 닉네임을 쓰려는 다른 트랜잭션을 커밋할 때까지 기다리게 한다. 아직 없는 이름이라 잠글 행이 없다.
     * 소문자로 맞추는 일을 DB에 맡겨 유니크 인덱스와 기준을 같게 한다.
     */
    @Query(value = "select 1 from pg_advisory_xact_lock(hashtextextended('nickname:' || lower(:nickname), 0))",
            nativeQuery = true)
    Integer lockNickname(@Param("nickname") String nickname);

    Optional<Member> findByLoginId(String loginId);

    /**
     * 비밀번호를 확인할 값만 읽는다. 엔티티로 읽으면 뒤이어 {@link #findByIdForUpdate}로 잠가도
     * 먼저 읽은 옛 값이 그대로 나온다.
     */
    @Query("select new com.back.domain.member.repository.LoginCredential(m.id, m.password) "
            + "from Member m where m.loginId = :loginId and m.deletedAt is null")
    Optional<LoginCredential> findCredential(@Param("loginId") String loginId);

    /**
     * 회원 행을 커밋할 때까지 잠그고 읽는다. 로그인, 비밀번호·닉네임·프로필 변경, 가입 완료, 탈퇴는 모두 이것으로 읽어
     * 한 회원에 대해 차례로 처리된다. 같은 트랜잭션에서 이 회원을 먼저 읽지 않아야 최신 값이 나온다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Member m where m.id = :id")
    Optional<Member> findByIdForUpdate(@Param("id") Long id);

    /**
     * 회원 행을 잠그고, 기다리는 사이 탈퇴하거나 신청하지 않았는지 다시 본다.
     * 그러지 않으면 탈퇴가 지운 정보를 늦게 끝난 저장이 되살린다.
     */
    default Optional<Member> lockActive(Long id) {
        return findByIdForUpdate(id).filter(Member::isActive);
    }

    /** 취소할 수 있는 기간이 지난 회원을 번호 순서로 읽는다. */
    @Query("select m.id from Member m where m.withdrawalRequestedAt <= :cutoff and m.id > :afterId order by m.id")
    List<Long> findIdsToErase(@Param("cutoff") LocalDateTime cutoff, @Param("afterId") Long afterId, Limit limit);

    long countByWithdrawalRequestedAtBefore(LocalDateTime time);

    @Query("select m.id from Member m where m.withdrawalRequestedAt is not null")
    Set<Long> findLeavingIds();

    /** {@code email}은 {@link MemberIdentity#email}로 맞춘 값이어야 한다. */
    @Query("select new com.back.domain.member.repository.EmailOwner("
            + "m.id, m.loginId, m.password, m.withdrawalRequestedAt) "
            + "from Member m where m.email = :email")
    Optional<EmailOwner> findEmailOwner(@Param("email") String email);

    /** 비밀번호로 로그인할 수 있는 회원만 찾는다. {@code email}은 {@link MemberIdentity#email}로 맞춘 값이어야 한다. */
    @Query("select m.id from Member m where m.email = :email and m.password is not null and m.deletedAt is null")
    Optional<Long> findIdWithPasswordByEmail(@Param("email") String email);

    @Query("select m.loginId from Member m where m.id = :id and m.deletedAt is null")
    Optional<String> findLoginId(@Param("id") Long id);

    @Query("select new com.back.global.security.MemberAccess(m.role, m.onboardingComplete) "
            + "from Member m where m.id = :id and m.deletedAt is null and m.withdrawalRequestedAt is null")
    Optional<MemberAccess> findActiveAccess(@Param("id") Long id);

    /** {@code email}은 {@link MemberIdentity#email}로 맞춘 값이어야 한다. */
    Optional<Member> findByEmail(String email);
}
