'use client';

import Link from 'next/link';
import { AuthorBadge } from '@/components/feed/AuthorBadge';
import { HomeSection } from '@/components/home/HomeSection';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { RelativeTime } from '@/components/ui/RelativeTime';
import { SectionFailed } from '@/components/ui/SectionFailed';
import type { PageResponse, PostSort, PublicPost } from '@/lib/home/types';
import { excerpt } from '@/lib/text';
import type { Load } from '@/lib/useLoad';

const SORTS: { key: PostSort; label: string }[] = [{ key: 'LATEST', label: '최신' }, { key: 'POPULAR', label: '인기' }];

type HomePostsProps = {
  posts: Load<PageResponse<PublicPost>>;
  sort: PostSort;
  onSort: (sort: PostSort) => void;
  /** 비회원인 것이 확인됐는지. 글을 누르면 로그인 화면이 나오는 것을 미리 알린다. */
  isGuest: boolean;
  now: Date;
};

/** 피드 맛보기. 공개 응답에는 회원 번호와 사진이 없어 이름과 글만 보인다. */
export function HomePosts({ posts, sort, onSort, isGuest, now }: HomePostsProps) {
  const items = posts.data?.content ?? [];

  return (
    <HomeSection id="posts-heading" title="피드" more={{ href: '/feed', label: '전체 보기' }}
      extra={(
        <div role="group" aria-label="글 순서" className="flex">
          {SORTS.map(({ key, label }) => (
            <button key={key} type="button" aria-pressed={sort === key} onClick={() => onSort(key)}
              className={`min-h-11 px-2 text-sm ${sort === key ? 'font-bold' : 'text-ink-muted'}`}>{label}</button>
          ))}
        </div>
      )}>
      {isGuest && <p className="pb-3 text-sm text-ink-muted">글 전체와 댓글은 로그인하면 볼 수 있습니다.</p>}
      {posts.status === 'loading' && <ListSkeleton />}
      {posts.status === 'failed' && <SectionFailed what="글" onRetry={posts.retry} />}
      {posts.status === 'ready' && items.length === 0 && (
        <p className="border-t border-line py-4 text-sm text-ink-muted">
          {sort === 'POPULAR' ? '최근 30일 동안 올라온 글이 없습니다. 최신 글을 확인해 보세요.' : '아직 올라온 글이 없습니다.'}
        </p>
      )}
      <ul>
        {items.map((post) => (
          <li key={post.id} className="relative border-t border-line py-4 hover:bg-surface-muted/50">
            <p className="flex flex-wrap items-baseline gap-x-1.5 text-sm">
              <AuthorBadge author={post.author ?? { nickname: '알 수 없음', verified: false }} strong />
              <RelativeTime value={post.createdAt} now={now} />
            </p>
            <Link href={`/feed/${post.id}`} aria-label={`${post.author?.nickname ?? '알 수 없음'}: ${excerpt(post.content)}`} className="mt-1 line-clamp-2 break-words leading-relaxed after:absolute after:inset-0">{post.content}</Link>
            <p className="mt-1.5 text-[13px] tabular-nums text-ink-faint">좋아요 {post.likeCount} · 댓글 {post.commentCount}</p>
          </li>
        ))}
      </ul>
    </HomeSection>
  );
}
