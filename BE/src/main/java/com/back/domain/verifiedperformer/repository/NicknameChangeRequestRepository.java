package com.back.domain.verifiedperformer.repository;

import com.back.domain.verifiedperformer.entity.NicknameChangeRequest;
import com.back.domain.verifiedperformer.entity.NicknameChangeStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NicknameChangeRequestRepository extends JpaRepository<NicknameChangeRequest, Long> {

    Optional<NicknameChangeRequest> findByMemberIdAndStatus(Long memberId, NicknameChangeStatus status);

    List<NicknameChangeRequest> findByMemberId(Long memberId);

    Optional<NicknameChangeRequest> findTopByMemberIdOrderByIdDesc(Long memberId);

    /** 회원 행을 잠그기 전에는 신청을 엔티티로 읽지 않는다. 먼저 읽으면 잠근 뒤에도 옛 상태가 나온다. */
    @Query("select r.memberId from NicknameChangeRequest r where r.id = :id")
    Optional<Long> findMemberId(@Param("id") Long id);

    /** 다른 회원이 심사받고 있는 이름인가. 대소문자만 달라도 같은 이름이다. */
    @Query("select count(r) > 0 from NicknameChangeRequest r where r.status = NicknameChangeStatus.PENDING "
            + "and lower(r.requestedNickname) = lower(:nickname) and r.memberId <> :exceptMemberId")
    boolean existsPending(@Param("nickname") String nickname, @Param("exceptMemberId") Long exceptMemberId);

    List<NicknameChangeRequest> findByStatusAndIdLessThanOrderByIdDesc(NicknameChangeStatus status, Long before,
            Limit limit);
}
