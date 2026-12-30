package com.back.support;

import static org.mockito.Mockito.mock;

import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberLocks;
import com.back.domain.member.service.MemberNicknames;
import com.back.domain.notification.service.NotificationRecorder;
import com.back.domain.verifiedperformer.dto.request.ApproveRequest;
import com.back.domain.verifiedperformer.dto.response.ApplicationResponse;
import com.back.domain.verifiedperformer.repository.NicknameChangeRequestRepository;
import com.back.domain.verifiedperformer.repository.VerificationApplicationRepository;
import com.back.domain.verifiedperformer.service.NicknameReservations;
import com.back.domain.verifiedperformer.service.OwnershipCodes;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import java.time.Clock;

/** 스프링 없이 서비스를 조립하는 테스트용. 닉네임 변경 신청은 다루지 않는다. */
public final class TestVerification {

    private TestVerification() {
    }

    public static VerifiedPerformerService service(VerificationApplicationRepository applications,
            MemberRepository members) {
        return new VerifiedPerformerService(applications, new MemberLocks(members), mock(NicknameReservations.class),
                mock(NotificationRecorder.class), new OwnershipCodes(Clock.systemDefaultZone()));
    }

    /** 그 회원의 심사 중인 신청을 지금 코드로 승인한다. */
    public static void approve(VerifiedPerformerService service, Long memberId, Long adminId) {
        ApplicationResponse pending = service.getMyLatestApplication(memberId);
        service.approve(pending.id(), adminId, new ApproveRequest(pending.ownershipCode().code(), "계정에서 코드를 확인"));
    }

    public static MemberNicknames nicknames(MemberRepository members, NicknameChangeRequestRepository requests) {
        return new MemberNicknames(members, new NicknameReservations(requests));
    }
}
