'use client';

import Link from 'next/link';
import type { FollowCounts } from '@/lib/follow/types';
import { useLoad } from '@/lib/useLoad';

/** 내 프로필의 팔로잉과 팔로워. 수를 읽지 못해도 목록으로는 갈 수 있다. */
export function FollowCountLinks({ account }: { account: number }) {
  const { data } = useLoad<FollowCounts>('/api/bff/members/me/follow-counts', '', account);
  const links = [
    { href: '/profile/following', label: '팔로잉', count: data?.following },
    { href: '/profile/followers', label: '팔로워', count: data?.followers },
  ];
  return (
    <p className="mt-3 flex gap-5">
      {links.map(({ href, label, count }) => (
        <Link key={href} href={href} className="inline-flex min-h-11 items-center gap-1.5 text-ink-muted">
          {label}{count !== undefined && <> <span className="font-bold tabular-nums text-ink">{count.toLocaleString('ko-KR')}</span></>}
        </Link>
      ))}
    </p>
  );
}
