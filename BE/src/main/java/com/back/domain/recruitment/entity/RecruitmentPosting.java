package com.back.domain.recruitment.entity;

import java.util.Optional;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import jakarta.persistence.OneToMany;
import jakarta.persistence.CascadeType;
import com.back.domain.member.entity.Instrument;
import com.back.global.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;

/** 구인 공고. 작성자는 원시 authorId(Long)로만 참조한다. 삭제는 soft delete. */
@Entity
@Table(name = "recruitment_posting")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecruitmentPosting extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long authorId;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(length = 2000)
    private String description;

    /** 모집하는 악기들. 비어 있지 않게 저장한다(검증은 요청 DTO에서). */
    @OneToMany(mappedBy = "posting", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 100)
    private List<RecruitmentPart> parts = new ArrayList<>();

    /** 활동 지역({@link Region}). 지역을 고르게 하기 전의 공고는 null이다. */
    @Column(length = 10)
    private String regionCode;

    @Column(length = 200)
    private String location;

    /** 지역처럼 옛 공고는 null이다. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private PayType payType;

    @Column(length = 200)
    private String fee;

    /** 모집 마감 일시. null 이면 상시 모집. */
    private LocalDateTime deadline;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RecruitmentStatus status;

    private LocalDateTime deletedAt;

    private RecruitmentPosting(Long authorId, RecruitmentDetails details) {
        this.authorId = authorId;
        this.status = RecruitmentStatus.OPEN;
        edit(details);
    }

    public static RecruitmentPosting create(Long authorId, RecruitmentDetails details) {
        return new RecruitmentPosting(authorId, details);
    }

    /** 공고 내용을 전체 교체한다(PUT 시맨틱). 작성자·상태·삭제는 바꾸지 않는다. */
    public void edit(RecruitmentDetails details) {
        this.title = details.title();
        this.description = details.description();
        this.regionCode = details.regionCode();
        this.location = details.location();
        this.payType = details.payType();
        this.fee = details.fee();
        this.deadline = details.deadline();
        replaceParts(details.headcounts());
    }

    /** 남는 악기의 행은 그대로 두고 인원만 바꾼다. 지우고 다시 넣으면 유니크 제약에 걸린다. */
    private void replaceParts(Map<Instrument, Integer> headcounts) {
        parts.removeIf(part -> !headcounts.containsKey(part.getInstrument()));
        headcounts.forEach((instrument, headcount) -> findPart(instrument).ifPresentOrElse(
                part -> part.changeHeadcount(headcount),
                () -> parts.add(new RecruitmentPart(this, instrument, headcount))));
    }

    public Optional<RecruitmentPart> findPart(Instrument instrument) {
        return parts.stream().filter(part -> part.getInstrument() == instrument).findFirst();
    }

    public void close() {
        this.status = RecruitmentStatus.CLOSED;
    }

    public void delete() {
        this.deletedAt = LocalDateTime.now();
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    /** 마감 여부(파생): 수동 CLOSED 이거나 deadline 이 지났으면 마감. */
    public boolean isClosed(LocalDateTime now) {
        return status == RecruitmentStatus.CLOSED
                || (deadline != null && !now.isBefore(deadline));
    }
}
