package com.back.domain.recruitment.dto;

/** 지원 목록에 함께 보여 주는 공고. 지운 공고는 제목이 null이다. */
public record PostingBrief(String title, PostingState state) {
}
