package com.back.domain.recruitment.entity;

import com.back.domain.member.entity.Instrument;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 공고가 모집하는 악기 하나와 그 인원. 확정 인원은 저장하지 않고 수락된 지원을 세어 구한다. */
@Entity
@Table(name = "recruitment_part")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecruitmentPart {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "posting_id", nullable = false)
    private RecruitmentPosting posting;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Instrument instrument;

    /** 모집 인원. null이면 미정이라 인원으로 막지 않는다. */
    private Integer headcount;

    RecruitmentPart(RecruitmentPosting posting, Instrument instrument, Integer headcount) {
        this.posting = posting;
        this.instrument = instrument;
        this.headcount = headcount;
    }

    void changeHeadcount(Integer headcount) {
        this.headcount = headcount;
    }

    /** 확정 인원이 모집 인원에 닿았는지. */
    public boolean isFull(long accepted) {
        return headcount != null && accepted >= headcount;
    }
}
