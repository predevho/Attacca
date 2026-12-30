package com.back.domain.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import com.back.domain.member.dto.request.UpdateProfileRequest;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberProfileService;
import com.back.domain.member.service.MemberQueryService;
import com.back.domain.verifiedperformer.dto.request.ApplyRequest;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** 비회원이 읽는 도중 인증이 회수되면, 회수된 뒤에 쓴 소개는 보이지 않아야 한다. */
@SpringBootTest
@ActiveProfiles("test")
class PublicProfileRaceTest {

    @Autowired MemberRepository members;
    @Autowired MemberProfileService profiles;
    @Autowired MemberQueryService queries;
    @MockitoSpyBean VerifiedPerformerService verification;

    @Test
    void 공개_여부를_확인한_시점의_내용만_보인다() {
        Long id = members.save(Member.createLocal("performer", "pw", "performer@attacca.com", "연주자")).getId();
        profiles.updateMyProfile(id, new UpdateProfileRequest(List.of(), "공개한 소개"));
        Long application = verification.apply(id, new ApplyRequest("경력", List.of(), true)).id();
        com.back.support.TestVerification.approve(verification, id, 99L);

        doAnswer(check -> {
            Object publicIds = check.callRealMethod();
            CompletableFuture.runAsync(() -> {
                verification.revoke(application, 99L, "확인 불가");
                profiles.updateMyProfile(id, new UpdateProfileRequest(List.of(), "회수된 뒤에 쓴 소개"));
            }).get(10, TimeUnit.SECONDS);
            return publicIds;
        }).when(verification).findPublicProfileMemberIds(any());

        assertThat(queries.getPublicProfile(id).bio()).isEqualTo("공개한 소개");
    }
}
