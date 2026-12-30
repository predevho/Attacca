package com.back.domain.recruitment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

/** 활동 지역. 시·도, 시·군·구, 그리고 온라인과 전국. 마이그레이션으로만 바꾼다. */
@Entity
@Immutable
@Table(name = "region")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Region {

    /** 행정구역 코드. 시·도는 2자리, 시·군·구는 5자리다. */
    @Id
    @Column(length = 10)
    private String code;

    @Column(nullable = false, length = 50)
    private String name;

    /** 시·군·구가 속한 시·도. 시·도와 온라인, 전국은 null이다. */
    @Column(length = 10)
    private String parentCode;

    @Column(nullable = false)
    private int sortOrder;

    /** 폐지된 지역은 false. 새로 고를 수 없지만 옛 공고에는 그대로 보인다. */
    @Column(nullable = false)
    private boolean active;
}
