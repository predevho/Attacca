package com.back.domain.feed.service;

import com.back.domain.feed.dto.response.CommentResponse;
import com.back.domain.feed.dto.request.CreateCommentRequest;
import com.back.global.common.CursorPage;
import com.back.domain.feed.entity.Comment;
import com.back.domain.feed.repository.CommentLikeRepository;
import com.back.domain.feed.repository.CommentRepository;
import com.back.domain.feed.repository.LikeSummary;
import com.back.domain.feed.repository.PostRepository;
import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.member.service.MemberQueryService;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 평면 댓글 작성/목록/삭제. 대상 게시글 존재(미삭제)를 서비스에서 확인한다. */
@Service
@RequiredArgsConstructor
public class FeedCommentService {

    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final CommentLikeRepository commentLikeRepository;
    private final MemberQueryService memberQueryService;

    @Transactional
    public CommentResponse createComment(Long authorId, Long postId, CreateCommentRequest request) {
        requireActivePost(postId);
        Comment saved = commentRepository.save(Comment.create(postId, authorId, request.content()));
        MemberDisplay author = memberQueryService.findDisplaysByIds(Set.of(authorId)).get(authorId);
        return toResponse(saved, author, LikeSummary.none());
    }

    @Transactional(readOnly = true)
    public CursorPage<CommentResponse, Long> getComments(Long viewerId, Long postId, Long cursor,
            int size) {
        requireActivePost(postId);
        List<Comment> comments =
                commentRepository.findCommentPage(postId, cursor, PageRequest.of(0, size + 1));
        boolean hasNext = comments.size() > size;
        List<Comment> page = hasNext ? comments.subList(0, size) : comments;
        if (page.isEmpty()) {
            return new CursorPage<>(List.of(), null);
        }
        List<Long> commentIds = page.stream().map(Comment::getId).toList();
        Set<Long> authorIds = page.stream().map(Comment::getAuthorId).collect(Collectors.toSet());

        Map<Long, MemberDisplay> authors = memberQueryService.findDisplaysByIds(authorIds);
        Map<Long, LikeSummary> likes = commentLikeRepository.summarize(viewerId, commentIds).stream()
                .collect(Collectors.toMap(LikeSummary::id, Function.identity()));

        List<CommentResponse> items = page.stream()
                .map(c -> toResponse(c, authors.get(c.getAuthorId()),
                        likes.getOrDefault(c.getId(), LikeSummary.none())))
                .toList();
        Long nextCursor = hasNext ? page.get(page.size() - 1).getId() : null;
        return new CursorPage<>(items, nextCursor);
    }

    @Transactional
    public void deleteComment(Long requesterId, boolean requesterIsAdmin, Long commentId) {
        Comment comment = commentRepository.findByIdAndDeletedAtIsNull(commentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.COMMENT_NOT_FOUND));
        if (!comment.getAuthorId().equals(requesterId) && !requesterIsAdmin) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        comment.delete();
    }

    private void requireActivePost(Long postId) {
        if (postRepository.findByIdAndDeletedAtIsNull(postId).isEmpty()) {
            throw new BusinessException(ErrorCode.POST_NOT_FOUND);
        }
    }

    private CommentResponse toResponse(Comment comment, MemberDisplay author, LikeSummary likes) {
        return new CommentResponse(comment.getId(), comment.getPostId(), author,
                comment.getContent(), likes.count(), likes.likedByMe(), comment.getCreatedAt());
    }
}
