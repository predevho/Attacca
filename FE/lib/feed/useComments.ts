'use client';

import { useCallback, useState } from 'react';
import { getBff } from '@/lib/api';
import type { Comment, CursorPage } from '@/lib/feed/types';
import { likeStore } from '@/lib/feed/likeStore';
import { useInfiniteList } from '@/lib/feed/useInfiniteList';

/**
 * 글 하나의 댓글. 서버는 오래된 순으로 나누어 준다.
 *
 * 방금 쓴 댓글은 받은 목록과 따로 둔다. 아직 읽지 않은 댓글이 사이에 있을 수 있는데 한 목록에 넣으면
 * 다음 쪽이 내 댓글 뒤에 붙거나, 늦게 온 첫 쪽이 내 댓글을 지운다.
 * 지운 댓글도 기억해 두어, 지우기 전에 보낸 조회가 늦게 와도 다시 나타나지 않게 한다.
 */
export function useComments(postId: string) {
  const [written, setWritten] = useState<Comment[]>([]);
  const [removedIds, setRemovedIds] = useState<ReadonlySet<number>>(new Set());

  const fetchPage = useCallback(async (cursor: number | null): Promise<CursorPage<Comment> | null> => {
    const since = likeStore.mark();
    const r = await getBff<CursorPage<Comment>>(`/api/bff/feed/posts/${postId}/comments${cursor == null ? '' : `?cursor=${cursor}`}`);
    if (!r.ok || !r.data) return null;
    likeStore.refreshed('comment', r.data.items.map((comment) => comment.id), since);
    return r.data;
  }, [postId]);

  const { items, isLoading, error, loaded, hasMore, retry } = useInfiniteList<Comment>(fetchPage);
  const received = new Set(items.map((comment) => comment.id));

  return {
    /** 서버에서 차례로 받은 댓글. */
    comments: items.filter((comment) => !removedIds.has(comment.id)),
    /** 방금 썼고 아직 서버 목록에서 만나지 못한 댓글. `comments`와 읽지 않은 구간 뒤에 놓는다. */
    written: written.filter((comment) => !received.has(comment.id) && !removedIds.has(comment.id)),
    isLoading, error, loaded, hasMore,
    loadMore: retry,
    add: (comment: Comment) => setWritten((prev) => [...prev, comment]),
    remove: (id: number) => setRemovedIds((prev) => new Set(prev).add(id)),
  };
}
