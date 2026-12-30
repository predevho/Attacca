package com.back.domain.feed.repository;

/** 글이나 댓글 하나의 좋아요 수와, 보는 사람이 눌렀는지. 따로 읽으면 그 사이 누른 좋아요 때문에 "0개인데 눌림"이 될 수 있다. */
public record LikeSummary(Long id, long count, boolean likedByMe) {

    /** JPQL이 쓴다. */
    public LikeSummary(Long id, Long count, Long mine) {
        this(id, count.longValue(), mine > 0);
    }

    static final LikeSummary NONE = new LikeSummary(null, 0L, false);

    public static LikeSummary none() {
        return NONE;
    }
}
