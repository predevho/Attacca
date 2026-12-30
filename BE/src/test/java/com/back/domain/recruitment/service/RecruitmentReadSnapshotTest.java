package com.back.domain.recruitment.service;

import static com.back.support.TestRecruitment.SEOCHO;
import static com.back.support.TestRecruitment.partRequests;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import com.back.domain.member.entity.Instrument;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberQueryService;
import com.back.domain.recruitment.dto.RecruitmentScope;
import com.back.domain.recruitment.dto.RecruitmentSearch;
import com.back.domain.recruitment.dto.request.RecruitmentPostingRequest;
import com.back.domain.recruitment.dto.response.RecruitmentPartResponse;
import com.back.domain.recruitment.dto.response.RecruitmentPostingResponse;
import com.back.domain.recruitment.entity.PayType;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** 공고를 여러 번에 나눠 읽는 사이 작성자가 파트를 바꿔도, 본문과 파트가 같은 시점의 것이어야 한다. */
@SpringBootTest
@ActiveProfiles("test")
class RecruitmentReadSnapshotTest {

    @MockitoSpyBean MemberQueryService memberQueries;
    @Autowired RecruitmentPostingService postings;
    @Autowired MemberRepository members;

    private Long author;
    private Long posting;

    @BeforeEach
    void setUp() {
        String name = "u" + System.nanoTime();
        author = members.save(Member.createLocal(name, "pw", name + "@attacca.com", name.substring(0, 12))).getId();
        posting = postings.register(author, request("첼로 모집", Instrument.CELLO)).id();
    }

    @Test
    void 상세() {
        assertOldPosting(() -> postings.getPosting(posting));
    }

    @Test
    void 목록() {
        assertOldPosting(() -> postings.getPostings(RecruitmentSearch.of(RecruitmentScope.OPEN), null, 10).items()
                .stream().filter(p -> p.id().equals(posting)).findFirst().orElseThrow());
    }

    private void assertOldPosting(Supplier<RecruitmentPostingResponse> read) {
        AtomicBoolean edited = new AtomicBoolean();
        // 작성자를 읽는 순간은 공고 본문을 읽은 뒤이고 파트를 읽기 전이다.
        doAnswer(call -> {
            if (edited.compareAndSet(false, true)) {
                CompletableFuture.runAsync(() -> postings.editPosting(author, posting,
                        request("비올라 모집", Instrument.VIOLA))).get(10, TimeUnit.SECONDS);
            }
            return call.callRealMethod();
        }).when(memberQueries).findDisplaysByIds(any());

        RecruitmentPostingResponse response = read.get();

        assertThat(edited).isTrue();
        assertThat(response.title()).isEqualTo("첼로 모집");
        assertThat(response.parts()).extracting(RecruitmentPartResponse::instrument).containsExactly(Instrument.CELLO);
        assertThat(postings.getPosting(posting).title()).isEqualTo("비올라 모집");
    }

    private static RecruitmentPostingRequest request(String title, Instrument instrument) {
        return new RecruitmentPostingRequest(title, null, partRequests(1, instrument), SEOCHO, null, PayType.PAID,
                null, null, List.of());
    }
}
