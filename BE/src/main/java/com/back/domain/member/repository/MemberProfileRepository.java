package com.back.domain.member.repository;

import com.back.domain.member.entity.MemberProfile;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberProfileRepository extends JpaRepository<MemberProfile, Long> {

    Optional<MemberProfile> findByMemberId(Long memberId);

    /** 이미지가 있는 회원의 키만 읽는다. 목록마다 부르므로 악기 컬렉션이 딸린 엔티티를 읽지 않는다. */
    @Query("select p.member.id as memberId, p.profileImageKey as imageKey from MemberProfile p "
            + "where p.member.id in :memberIds and p.profileImageKey is not null")
    List<MemberImageKey> findImageKeysByMemberIds(@Param("memberIds") Collection<Long> memberIds);
}
