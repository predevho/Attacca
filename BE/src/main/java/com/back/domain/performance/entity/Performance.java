package com.back.domain.performance.entity;

import com.back.global.common.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;

/** 연주회/공연. 주최자는 원시 organizerId(Long)로만 참조한다. 삭제는 soft delete이고, 취소는 삭제와 다르다. */
@Entity
@Table(name = "performance")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Performance extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long organizerId;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(length = 2000)
    private String description;

    @Column(nullable = false)
    private LocalDateTime performedAt;

    @Column(nullable = false, length = 200)
    private String venue;

    @Column(length = 2000)
    private String program;

    @Column(length = 200)
    private String ticketInfo;

    @Column(length = 500)
    private String ticketUrl;

    @Column(name = "poster_image_key")
    private String posterImageKey;

    private LocalDateTime deletedAt;

    /** 취소한 시각. 취소하지 않았으면 사유와 함께 null이다. */
    private LocalDateTime canceledAt;

    @Column(length = 500)
    private String cancelReason;

    /** 관리자가 숨긴 시각. 숨기지 않았으면 사유와 함께 null이다. */
    private LocalDateTime hiddenAt;

    @Column(length = 500)
    private String hiddenReason;

    /** 내용이 바뀔 때마다 오른다. 관리자가 보고 판단한 내용이 그대로인지 비교하는 데 쓴다. */
    @Column(nullable = false)
    private int contentVersion;

    /** 바뀌기 전의 일정들. 먼저 바뀐 것부터다. */
    @OneToMany(mappedBy = "performance", cascade = CascadeType.ALL)
    @OrderBy("id")
    @BatchSize(size = 100)
    private List<PerformanceScheduleChange> scheduleChanges = new ArrayList<>();

    private Performance(Long organizerId, String title, String description, LocalDateTime performedAt,
            String venue, String program, String ticketInfo, String ticketUrl) {
        this.organizerId = organizerId;
        this.title = title;
        this.description = description;
        this.performedAt = toSeconds(performedAt);
        this.venue = venue;
        this.program = program;
        this.ticketInfo = ticketInfo;
        this.ticketUrl = ticketUrl;
    }

    public static Performance create(Long organizerId, String title, String description,
            LocalDateTime performedAt, String venue, String program, String ticketInfo,
            String ticketUrl) {
        return new Performance(organizerId, title, description, performedAt, venue, program,
                ticketInfo, ticketUrl);
    }

    /**
     * 본문 필드를 전체 교체한다(PUT 시맨틱). 주최자·포스터·삭제상태는 바꾸지 않는다.
     * 일시나 장소가 바뀌면 이전 일정을 남긴다. 이미 예매한 사람이 무엇이 바뀌었는지 알아야 한다.
     */
    public void edit(String title, String description, LocalDateTime performedAt, String venue,
            String program, String ticketInfo, String ticketUrl) {
        if (!this.performedAt.isEqual(toSeconds(performedAt)) || !this.venue.strip().equals(venue.strip())) {
            scheduleChanges.add(new PerformanceScheduleChange(this, LocalDateTime.now()));
        }
        this.title = title;
        this.description = description;
        this.performedAt = toSeconds(performedAt);
        this.venue = venue;
        this.program = program;
        this.ticketInfo = ticketInfo;
        this.ticketUrl = ticketUrl;
        contentVersion++;
    }

    /** 화면은 초까지만 다룬다. 더 잘게 저장하면 다른 항목만 고쳐도 일시가 바뀐 것으로 보인다. */
    private static LocalDateTime toSeconds(LocalDateTime value) {
        return value.truncatedTo(ChronoUnit.SECONDS);
    }

    public void changePoster(String newKey) {
        this.posterImageKey = newKey;
        contentVersion++;
    }

    public void cancel(String reason) {
        this.canceledAt = LocalDateTime.now();
        this.cancelReason = reason;
        contentVersion++;
    }

    public boolean isCanceled() {
        return canceledAt != null;
    }

    public void hide(String reason) {
        this.hiddenAt = LocalDateTime.now();
        this.hiddenReason = reason;
    }

    public void restore() {
        this.hiddenAt = null;
        this.hiddenReason = null;
    }

    public boolean isHidden() {
        return hiddenAt != null;
    }

    public void delete() {
        this.deletedAt = LocalDateTime.now();
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }
}
