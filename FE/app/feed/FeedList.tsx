'use client';

import { useCallback } from 'react';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { PostRow } from '@/components/feed/PostRow';
import { PageContainer } from '@/components/layout/PageContainer';
import { EmptyState } from '@/components/ui/EmptyState';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { ListTail } from '@/components/ui/ListTail';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { getBff } from '@/lib/api';
import { loginHref } from '@/lib/auth/loginHref';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import { likeStore } from '@/lib/feed/likeStore';
import type { CursorPage, Post } from '@/lib/feed/types';
import { useInfiniteList } from '@/lib/feed/useInfiniteList';
import type { FollowCounts } from '@/lib/follow/types';
import { useListReturn } from '@/lib/navigation/useListReturn';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import { useReloadFromHere } from '@/lib/navigation/useReloadFromHere';
import { useLoad } from '@/lib/useLoad';
import { useNow } from '@/lib/useNow';

type Scope = 'ALL' | 'FOLLOWING';

const TABS: { scope: Scope; label: string; href: string }[] = [
  { scope: 'ALL', label: '전체', href: '/feed' },
  { scope: 'FOLLOWING', label: '팔로잉', href: '/feed?tab=following' },
];
const TEXT_LINK = 'inline-flex min-h-11 items-center font-semibold text-brand';

/** 팔로잉 탭이 비었을 때. 팔로우한 사람이 없는 것과 그 사람들이 글을 쓰지 않은 것을 구분한다. */
function FollowingEmpty({ account }: { account: number }) {
  const counts = useLoad<FollowCounts>('/api/bff/members/me/follow-counts', '', account);
  if (counts.status === 'loading') return <ListSkeleton rows={1} />;
  const links = (
    <span className="flex flex-wrap justify-center gap-x-5">
      <Link href="/feed" className={TEXT_LINK}>전체 글 보기</Link>
      <Link href="/performances" className={TEXT_LINK}>공연에서 연주자 찾기</Link>
    </span>
  );
  return counts.data?.following === 0
    ? <EmptyState title="아직 팔로우한 사람이 없습니다" description="이름을 눌러 프로필에서 팔로우하면 그 사람의 글이 여기에 모입니다." action={links} />
    : <EmptyState title="팔로우한 사람의 글이 아직 없습니다" action={links} />;
}

/** 누구의 피드인지 확인된 뒤에 그린다. 좋아요와 팔로잉이 회원마다 다르다. */
function Timeline({ scope, href, account }: { scope: Scope; href: string; account: number }) {
  const now = useNow();
  const moveTo = useMoveFromHere();
  const reload = useReloadFromHere();

  const fetchPage = useCallback(async (cursor: number | null): Promise<CursorPage<Post> | null> => {
    const since = likeStore.mark();
    const r = await getBff<CursorPage<Post>>(`/api/bff/feed/posts?scope=${scope}${cursor === null ? '' : `&cursor=${cursor}`}`, account);
    if (r.status === 401) moveTo(loginHref());
    if (r.status === 409) reload(); // 다른 계정으로 바뀌었다
    if (!r.ok || !r.data) return null;
    likeStore.refreshed('post', r.data.items.map((post) => post.id), since);
    return r.data;
  }, [scope, account, moveTo, reload]);

  const list = useInfiniteList<Post>(fetchPage);
  const { items, isLoading, error, loaded, hasMore, sentinelRef, retry } = list;
  // 같은 주소라도 계정이 다르면 다른 목록이다.
  const remember = useListReturn(`${href}#${account}`, list);

  if (!loaded) {
    return error
      ? <LoadFailed message="피드를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요." onRetry={retry} />
      : <ListSkeleton />;
  }
  if (items.length === 0) {
    return scope === 'FOLLOWING' ? <FollowingEmpty account={account} />
      : <EmptyState title="아직 올라온 글이 없습니다" description="첫 글을 남겨 보세요." />;
  }
  return (
    <>
      <ul>{items.map((post) => <PostRow key={post.id} post={post} now={now} account={account} onOpen={remember} />)}</ul>
      <ListTail isLoading={isLoading} error={error} hasMore={hasMore} sentinelRef={sentinelRef} retry={retry} />
    </>
  );
}

/** 피드 화면. 전체 글과 팔로우한 사람의 글을 주소로 나눈다. */
export function FeedList() {
  const { me, failed: identityFailed } = useRequireMe();
  const current = TABS[useSearchParams().get('tab') === 'following' ? 1 : 0];

  return (
    <PageContainer width="narrow" className="pb-8 pt-2 md:pt-6">
      <h1 className="flex min-h-11 items-center text-2xl font-bold tracking-tight">피드</h1>
      <Link href="/feed/new" className="mb-2 mt-2 flex min-h-11 items-center justify-between gap-3 rounded-[22px] bg-surface-muted px-4 text-ink-muted">
        오늘 연습은 어땠나요?<span className="text-sm font-semibold text-brand">글쓰기</span>
      </Link>
      <nav aria-label="피드 범위" className="flex gap-5">
        {TABS.map((tab) => (
          <Link key={tab.scope} href={tab.href} scroll={false} aria-current={tab === current ? 'page' : undefined}
            className={`inline-flex min-h-11 items-center ${tab === current ? 'font-bold shadow-[inset_0_-2px_var(--ink)]' : 'text-ink-faint'}`}>
            {tab.label}
          </Link>
        ))}
      </nav>
      {identityFailed ? <LoadFailed />
        : me ? <Timeline key={`${current.scope}:${me.id}`} scope={current.scope} href={current.href} account={me.id} />
          : <ListSkeleton />}
    </PageContainer>
  );
}
