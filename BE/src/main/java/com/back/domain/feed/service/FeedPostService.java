package com.back.domain.feed.service;

import com.back.domain.feed.dto.request.CreatePostRequest;
import com.back.domain.feed.dto.request.FeedScope;
import com.back.domain.feed.dto.request.UpdatePostRequest;
import com.back.domain.feed.dto.response.PostResponse;
import com.back.domain.feed.entity.FeedPostAttachment;
import com.back.domain.feed.entity.Post;
import com.back.domain.feed.repository.CommentRepository;
import com.back.domain.feed.repository.FeedPostAttachmentRepository;
import com.back.domain.feed.repository.IdCount;
import com.back.domain.feed.repository.LikeSummary;
import com.back.domain.feed.repository.PostLikeRepository;
import com.back.domain.feed.repository.PostRepository;
import com.back.domain.follow.service.FollowService;
import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.member.service.MemberQueryService;
import com.back.global.common.CursorPage;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.storage.attachment.AttachmentResponse;
import com.back.global.storage.metadata.FileMetadata;
import com.back.global.storage.FileService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 게시글 작성/조회/타임라인/수정/삭제. 작성자 표시정보는 MEMBER 협력으로 파생한다. */
@Service
@RequiredArgsConstructor
public class FeedPostService {

    private final PostRepository postRepository;
    private final PostLikeRepository postLikeRepository;
    private final CommentRepository commentRepository;
    private final MemberQueryService memberQueryService;
    private final FollowService followService;
    private final FeedPostAttachmentRepository feedPostAttachmentRepository;
    private final FileService fileService;

    @Transactional
    public PostResponse createPost(Long authorId, CreatePostRequest request) {
        Post saved = postRepository.save(Post.create(authorId, request.content()));
        attachTemporaryFiles(saved, authorId, request.attachmentIds());
        return toSingleResponse(authorId, saved);
    }

    @Transactional(readOnly = true)
    public PostResponse getPost(Long viewerId, Long postId) {
        Post post = findActivePost(postId);
        return toSingleResponse(viewerId, post);
    }

    /** 팔로우한 회원과 글을 같은 시점으로 읽는다. 그 사이 팔로우를 끊은 회원의 새 글이 섞이지 않는다. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CursorPage<PostResponse, Long> getTimeline(Long viewerId, FeedScope scope, Long cursor, int size) {
        List<Post> posts = switch (scope) {
            case ALL -> postRepository.findTimeline(cursor, PageRequest.of(0, size + 1));
            case FOLLOWING -> findFollowingPosts(viewerId, cursor, size + 1);
        };
        return CursorPage.of(posts, size, Post::getId, page -> toResponses(viewerId, page));
    }

    private List<Post> findFollowingPosts(Long viewerId, Long cursor, int limit) {
        Set<Long> followeeIds = followService.findFolloweeIds(viewerId);
        return followeeIds.isEmpty() ? List.of()
                : postRepository.findTimelineOf(followeeIds.toArray(Long[]::new), cursor, limit);
    }

    private List<PostResponse> toResponses(Long viewerId, List<Post> page) {
        if (page.isEmpty()) {
            return List.of();
        }
        List<Long> postIds = page.stream().map(Post::getId).toList();
        Set<Long> authorIds = page.stream().map(Post::getAuthorId).collect(Collectors.toSet());

        Map<Long, MemberDisplay> authors = memberQueryService.findDisplaysByIds(authorIds);
        Map<Long, LikeSummary> likes = postLikeRepository.summarize(viewerId, postIds).stream()
                .collect(Collectors.toMap(LikeSummary::id, Function.identity()));
        Map<Long, Long> commentCounts = toCountMap(commentRepository.countByPostIds(postIds));
        Map<Long, List<AttachmentResponse>> attachmentsByPostId = attachmentsByPostIds(postIds);

        return page.stream()
                .map(p -> toResponse(p, authors.get(p.getAuthorId()),
                        likes.getOrDefault(p.getId(), LikeSummary.none()),
                        commentCounts.getOrDefault(p.getId(), 0L),
                        attachmentsByPostId.getOrDefault(p.getId(), List.of())))
                .toList();
    }

    @Transactional
    public PostResponse editPost(Long editorId, Long postId, UpdatePostRequest request) {
        Post post = findActivePostForUpdate(postId);
        if (!post.getAuthorId().equals(editorId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        post.edit(request.content());
        attachTemporaryFiles(post, editorId, request.attachmentIds());
        return toSingleResponse(editorId, post);
    }

    @Transactional
    public void deletePost(Long requesterId, boolean requesterIsAdmin, Long postId) {
        Post post = findActivePost(postId);
        if (!post.getAuthorId().equals(requesterId) && !requesterIsAdmin) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        post.delete();
    }

    private Post findActivePost(Long postId) {
        return postRepository.findByIdAndDeletedAtIsNull(postId)
                .orElseThrow(() -> new BusinessException(ErrorCode.POST_NOT_FOUND));
    }

    /** 수정용 조회. 같은 글을 동시에 수정할 때 첨부 순번과 개수가 어긋나지 않도록 행을 잠근다. */
    private Post findActivePostForUpdate(Long postId) {
        return postRepository.findActiveByIdForUpdate(postId)
                .orElseThrow(() -> new BusinessException(ErrorCode.POST_NOT_FOUND));
    }

    private PostResponse toSingleResponse(Long viewerId, Post post) {
        MemberDisplay author = memberQueryService.findDisplaysByIds(Set.of(post.getAuthorId()))
                .get(post.getAuthorId());
        LikeSummary likes = postLikeRepository.summarize(viewerId, List.of(post.getId())).stream()
                .findFirst().orElse(LikeSummary.none());
        long commentCount = commentRepository.countByPostIdAndDeletedAtIsNull(post.getId());
        return toResponse(post, author, likes, commentCount,
                attachmentsByPostIds(List.of(post.getId())).getOrDefault(post.getId(), List.of()));
    }

    private PostResponse toResponse(Post post, MemberDisplay author, LikeSummary likes,
            long commentCount, List<AttachmentResponse> attachments) {
        return new PostResponse(post.getId(), author, post.getContent(), likes.count(), commentCount,
                likes.likedByMe(), attachments, post.getCreatedAt(), post.getUpdatedAt());
    }

    private Map<Long, Long> toCountMap(List<IdCount> counts) {
        return counts.stream().collect(Collectors.toMap(IdCount::getId, IdCount::getCount));
    }

    /** 새 첨부를 기존 첨부 뒤에 붙인다. */
    private void attachTemporaryFiles(Post post, Long authorId, List<Long> attachmentIds) {
        if (attachmentIds == null || attachmentIds.isEmpty()) {
            return;
        }
        List<FeedPostAttachment> existing = feedPostAttachmentRepository
                .findByPostIdOrderByDisplayOrder(post.getId());
        int nextOrder = existing.isEmpty()
                ? 0
                : existing.get(existing.size() - 1).getDisplayOrder() + 1;
        List<FileMetadata> files = fileService.claimTemporaryFiles(attachmentIds, authorId,
                existing.size());
        List<FeedPostAttachment> attachments = new ArrayList<>();
        for (int index = 0; index < files.size(); index++) {
            attachments.add(FeedPostAttachment.create(post, files.get(index),
                    nextOrder + index));
        }
        feedPostAttachmentRepository.saveAll(attachments);
    }

    private Map<Long, List<AttachmentResponse>> attachmentsByPostIds(List<Long> postIds) {
        Map<Long, List<AttachmentResponse>> attachmentsByPostId = new HashMap<>();
        for (FeedPostAttachment attachment : feedPostAttachmentRepository
                .findByPostIdInOrderByPostIdAscDisplayOrderAsc(postIds)) {
            attachmentsByPostId.computeIfAbsent(attachment.getPost().getId(), ignored -> new ArrayList<>())
                    .add(AttachmentResponse.of(attachment.getFileMetadata(),
                            fileService.getUrl(attachment.getFileMetadata().getStorageKey())));
        }
        return attachmentsByPostId;
    }
}
