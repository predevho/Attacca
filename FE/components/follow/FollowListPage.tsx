'use client';

import { useCallback } from 'react';
import Link from 'next/link';
import { AuthorBadge } from '@/components/feed/AuthorBadge';
import { PageContainer } from '@/components/layout/PageContainer';
import { Avatar } from '@/components/ui/Avatar';
import { BackLink } from '@/components/ui/BackLink';
import { EmptyState } from '@/components/ui/EmptyState';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { ListTail } from '@/components/ui/ListTail';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { getBff } from '@/lib/api';
import { loginHref } from '@/lib/auth/loginHref';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import type { Author, CursorPage } from '@/lib/feed/types';
import { useInfiniteList } from '@/lib/feed/useInfiniteList';
import { useListReturn } from '@/lib/navigation/useListReturn';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import { useReloadFromHere } from '@/lib/navigation/useReloadFromHere';

export type FollowListKind = 'following' | 'followers';

const TEXT: Record<FollowListKind, { title: string; empty: string; hint: string }> = {
  following: { title: '팔로잉', empty: '아직 팔로우한 사람이 없습니다', hint: '프로필에서 팔로우하면 그 사람의 글을 피드에서 모아 볼 수 있습니다.' },
  followers: { title: '팔로워', empty: '아직 나를 팔로우한 사람이 없습니다', hint: '피드에 글을 남기거나 공연을 올려 나를 알려 보세요.' },
};

function MemberRows({ kind, account }: { kind: FollowListKind; account: number }) {
  const moveTo = useMoveFromHere();
  const reload = useReloadFromHere();
  const fetchPage = useCallback(async (cursor: number | null) => {
    const r = await getBff<CursorPage<Author>>(`/api/bff/members/me/${kind}${cursor === null ? '' : `?cursor=${cursor}`}`, account);
    if (r.status === 401) moveTo(loginHref());
    if (r.status === 409) reload(); // 다른 계정으로 바뀌었다
    return r.ok && r.data ? r.data : null;
  }, [kind, account, moveTo, reload]);
  const list = useInfiniteList<Author>(fetchPage);
  // 같은 주소라도 계정이 다르면 다른 목록이다.
  const remember = useListReturn(`/profile/${kind}#${account}`, list);

  if (!list.loaded) return list.error ? <LoadFailed onRetry={list.retry} /> : <ListSkeleton />;
  if (list.items.length === 0) return <EmptyState title={TEXT[kind].empty} description={TEXT[kind].hint} />;
  return (
    <>
      <ul className="border-b border-line">
        {list.items.map((member) => (
          <li key={member.id} data-item-id={member.id} className="border-t border-line">
            <Link href={`/members/${member.id}`} onNavigate={() => remember(member.id)} className="flex min-h-16 items-center gap-3 py-2 hover:bg-surface-muted/50">
              <Avatar member={member} /><span className="min-w-0 wrap-anywhere"><AuthorBadge author={member} strong /></span>
            </Link>
          </li>
        ))}
      </ul>
      <ListTail {...list} />
    </>
  );
}

/** 내가 팔로우한 사람이나 나를 팔로우한 사람의 목록. 본인만 본다. */
export function FollowListPage({ kind }: { kind: FollowListKind }) {
  const { me, failed } = useRequireMe();
  return (
    <PageContainer width="narrow" className="pb-8 pt-2 md:pt-6">
      <BackLink href="/profile">내 프로필</BackLink>
      <h1 className="mb-4 mt-1 text-2xl font-bold tracking-tight">{TEXT[kind].title}</h1>
      {failed ? <LoadFailed /> : me ? <MemberRows key={me.id} kind={kind} account={me.id} /> : <ListSkeleton />}
    </PageContainer>
  );
}
