package com.back.domain.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.member.dto.PublicMemberDisplay;
import com.back.domain.member.entity.Member;
import com.back.domain.member.entity.MemberProfile;
import com.back.domain.member.repository.MemberProfileRepository;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.verifiedperformer.dto.request.GrantRequest;
import com.back.domain.verifiedperformer.repository.VerificationApplicationRepository;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import com.back.global.storage.FileService;
import com.back.support.TestVerification;
import jakarta.persistence.EntityManager;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

@DataJpaTest
class MemberQueryServiceTest {

    @Autowired EntityManager entityManager;
    @Autowired MemberRepository memberRepository;
    @Autowired MemberProfileRepository memberProfileRepository;
    @Autowired VerificationApplicationRepository verificationApplicationRepository;

    private final FileService fileService = mock(FileService.class);
    private MemberQueryService service;
    private VerifiedPerformerService verifiedPerformerService;

    @BeforeEach
    void setUp() {
        verifiedPerformerService = TestVerification.service(verificationApplicationRepository, memberRepository);
        service = new MemberQueryService(memberRepository, memberProfileRepository,
                verifiedPerformerService, fileService);
    }

    @Test
    void 회원_표시정보를_배치로_돌려주고_인증뱃지를_채운다() {
        Member a = memberRepository.save(Member.createLocal("a", "pw", "a@x.com", "가"));
        Member b = memberRepository.save(Member.createLocal("b", "pw", "b@x.com", "나"));
        verifiedPerformerService.grant(new GrantRequest(a.getId(), "지정", "공식 이메일로 확인"), 99L); // a 인증

        Map<Long, MemberDisplay> map = service.findDisplaysByIds(Set.of(a.getId(), b.getId()));

        assertThat(map.get(a.getId()).nickname()).isEqualTo("가");
        assertThat(map.get(a.getId()).verified()).isTrue();
        assertThat(map.get(b.getId()).verified()).isFalse();
    }

    @Test
    void 빈_입력은_빈_맵() {
        assertThat(service.findDisplaysByIds(Set.of())).isEmpty();
    }

    @Test
    void 프로필_이미지가_있는_회원만_주소를_채운다() {
        Member withImage = saveMember("a", "가");
        Member withoutImage = saveMember("b", "나");
        Member withoutProfile = saveMember("c", "다");
        saveProfile(withImage, "profile/a.png");
        saveProfile(withoutImage, null);
        when(fileService.getUrl("profile/a.png")).thenReturn("https://files/a.png");

        Map<Long, MemberDisplay> map = service.findDisplaysByIds(
                Set.of(withImage.getId(), withoutImage.getId(), withoutProfile.getId()));

        assertThat(map.get(withImage.getId()).profileImageUrl()).isEqualTo("https://files/a.png");
        assertThat(map.get(withoutImage.getId()).profileImageUrl()).isNull();
        assertThat(map.get(withoutProfile.getId()).profileImageUrl()).isNull();
    }

    @Test
    void 탈퇴한_회원은_이미지_키가_남아_있어도_주소를_주지_않는다() {
        Member member = saveMember("a", "가");
        saveProfile(member, "profile/a.png");
        member.erase();
        memberRepository.flush();

        MemberDisplay display = service.findDisplaysByIds(Set.of(member.getId())).get(member.getId());

        assertThat(display.nickname()).isEqualTo("탈퇴한회원");
        assertThat(display.profileImageUrl()).isNull();
        verifyNoInteractions(fileService);
    }

    @Test
    void 검색_결과에도_프로필_이미지를_채운다() {
        Member me = saveMember("me", "나야나");
        Member found = saveMember("a", "첼로연습중");
        saveProfile(found, "profile/a.png");
        when(fileService.getUrl("profile/a.png")).thenReturn("https://files/a.png");

        assertThat(service.searchDisplaysByNickname("첼로", me.getId(), 10))
                .containsExactly(new MemberDisplay(found.getId(), "첼로연습중", false, "https://files/a.png", true));
    }

    @Test
    void 공개_표시정보는_이미지를_읽지_않는다() {
        Member member = saveMember("a", "가");
        saveProfile(member, "profile/a.png");

        assertThat(service.findPublicDisplaysByIds(Set.of(member.getId())))
                .containsExactly(Map.entry(member.getId(), new PublicMemberDisplay(null, "가", false)));
        assertThat(service.findPublicDisplaysByIds(Set.of())).isEmpty();
        verifyNoInteractions(fileService);
    }

    @Test
    void 회원_수가_늘어도_쿼리_수는_같다() {
        Set<Long> one = Set.of(memberWithImage("x"));
        Set<Long> many = new HashSet<>();
        for (int i = 0; i < 12; i++) {
            many.add(memberWithImage("m" + i));
        }

        assertThat(queriesFor(many)).isEqualTo(queriesFor(one));
    }

    private Long memberWithImage(String id) {
        Member member = saveMember(id, "닉" + id);
        saveProfile(member, "profile/" + id + ".png");
        return member.getId();
    }

    private long queriesFor(Set<Long> ids) {
        entityManager.flush();
        entityManager.clear();
        Statistics statistics = entityManager.getEntityManagerFactory()
                .unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        service.findDisplaysByIds(ids);
        return statistics.getPrepareStatementCount();
    }

    private Member saveMember(String loginId, String nickname) {
        return memberRepository.save(Member.createLocal(loginId, "pw", loginId + "@x.com", nickname));
    }

    private void saveProfile(Member member, String imageKey) {
        MemberProfile profile = MemberProfile.create(member);
        profile.changeImage(imageKey);
        memberProfileRepository.saveAndFlush(profile);
    }
}
