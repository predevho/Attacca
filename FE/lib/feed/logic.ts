import type { CursorPage, Me, Post } from '@/lib/feed/types';

export const POST_MAX_LENGTH = 2000;

/** 다음 커서 페이지를 기존 목록 뒤에 붙인다. id 기준 중복은 제거(경합·재요청 방어). */
export function mergeCursorPage<T extends { id: number }, C>(prev: CursorPage<T, C>, page: CursorPage<T, C>): CursorPage<T, C> {
  const seen = new Set(prev.items.map((i) => i.id));
  const merged = [...prev.items];
  for (const item of page.items) {
    if (!seen.has(item.id)) {
      seen.add(item.id);
      merged.push(item);
    }
  }
  return { items: merged, nextCursor: page.nextCursor };
}

/** 무한스크롤 추가 로드 트리거 판단. 로딩 중이거나 끝(null)이면 막는다. */
export function shouldLoadMore(state: { isLoading: boolean; nextCursor: unknown }): boolean {
  return !state.isLoading && state.nextCursor !== null;
}

/**
 * `authorId` 가 undefined 일 수 있는 이유: 공개 응답에는 회원 id가 없다
 * (PublicMemberDisplay). 그 경우 누구도 수정할 수 없는 것이 맞다 —
 * 비로그인 화면에서 수정 버튼이 뜨지 않게 하는 것도 같은 규칙으로 처리된다.
 */
export function canEdit(me: Me | null, authorId: number | null | undefined): boolean {
  return me != null && authorId != null && me.id === authorId;
}

export function canDelete(me: Me | null, authorId: number | null | undefined): boolean {
  if (me == null) return false;
  // 어드민은 남의 글도 지울 수 있지만, 대상이 누구인지 모르면(공개 응답) 판단할 수 없다.
  if (authorId == null) return false;
  return me.id === authorId || me.role === 'ADMIN';
}

/**
 * 댓글 수를 낙관적으로 증감한 게시글을 돌려준다.
 *
 * 상세에서 댓글을 달거나 지워도 게시글의 `commentCount`는 그대로여서, 새로고침 전까지
 * 화면의 숫자가 실제와 어긋났다(목록으로 돌아가도 마찬가지). 서버 값을 다시 받아오는
 * 대신 여기서 맞춘다 — 요청 한 번을 아끼려는 게 아니라, 방금 한 행동이 즉시 보여야 해서다.
 */
export function withCommentDelta(post: Post, delta: number): Post {
  return { ...post, commentCount: Math.max(0, post.commentCount + delta) };
}

/** 고친 내용만 옮긴다. 응답에 든 댓글 수는 그사이 쓰거나 지운 댓글을 모를 수 있다. */
export function withEdit(post: Post, edited: Post): Post {
  return { ...post, content: edited.content, updatedAt: edited.updatedAt };
}
