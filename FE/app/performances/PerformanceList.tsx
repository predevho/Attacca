'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { PageContainer } from '@/components/layout/PageContainer';
import { PerformanceRow } from '@/components/performance/PerformanceRow';
import { EmptyState } from '@/components/ui/EmptyState';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { ListTail } from '@/components/ui/ListTail';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { getBff } from '@/lib/api';
import type { CursorPage, Me } from '@/lib/feed/types';
import { useInfiniteList } from '@/lib/feed/useInfiniteList';
import { useListReturn } from '@/lib/navigation/useListReturn';
import { groupByMonth } from '@/lib/performance/schedule';
import type { Performance } from '@/lib/performance/types';
import { useNow } from '@/lib/useNow';

type Scope = 'UPCOMING' | 'PAST';

const TABS: { scope: Scope; label: string; href: string }[] = [
  { scope: 'UPCOMING', label: '다가오는', href: '/performances' },
  { scope: 'PAST', label: '지난', href: '/performances?scope=past' },
];

function ScopeList({ scope, href }: { scope: Scope; href: string }) {
  const now = useNow();
  // 공개 경로로 읽는다. 로그인하지 않아도 목록이 보여야 한다.
  const fetchPage = useCallback(async (cursor: string | null) => {
    const after = cursor === null ? '' : `&cursor=${encodeURIComponent(cursor)}`;
    const r = await getBff<CursorPage<Performance, string>>(`/api/bff/public/performances?scope=${scope}${after}`);
    return r.ok && r.data ? r.data : null;
  }, [scope]);

  const list = useInfiniteList<Performance, string>(fetchPage);
  const { items, isLoading, error, loaded, hasMore, sentinelRef, retry } = list;
  const remember = useListReturn(href, list);

  if (!loaded) {
    return error
      ? <LoadFailed message="공연 목록을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요." onRetry={retry} />
      : <ListSkeleton />;
  }
  if (items.length === 0) {
    return <EmptyState title={scope === 'UPCOMING' ? '예정된 공연이 없습니다' : '지난 공연이 없습니다'} />;
  }
  return (
    <>
      {groupByMonth(items, now).map((group, index) => (
        <section key={group.key} aria-labelledby={`month-${group.key}`} className="mt-5">
          <h2 id={`month-${group.key}`} className="mb-2 text-lg font-bold">{group.label}</h2>
          <ul className="border-b border-line">
            {group.items.map((performance, i) => (
              <PerformanceRow key={performance.id} performance={performance} now={now} onOpen={remember}
                lead={scope === 'UPCOMING' && index === 0 && i === 0} />
            ))}
          </ul>
        </section>
      ))}
      <ListTail isLoading={isLoading} error={error} hasMore={hasMore} sentinelRef={sentinelRef} retry={retry} />
    </>
  );
}

/** 공연 목록 화면. 다가오는 공연과 지난 공연을 주소로 나눈다. */
export function PerformanceList() {
  const current = TABS[useSearchParams().get('scope') === 'past' ? 1 : 0];
  const [canRegister, setCanRegister] = useState(false);

  // 신원 조회는 올리기 버튼을 보일지만 정한다. 실패해도 로그인으로 보내지 않는다.
  // 이 화면은 비회원도 볼 수 있어야 한다.
  useEffect(() => {
    getBff<Me>('/api/bff/me/identity').then((r) => {
      if (r.ok && r.data) setCanRegister(true);
    });
  }, []);

  return (
    <PageContainer width="narrow" className="pb-8 pt-2 md:pt-6">
      <div className="flex min-h-11 items-center justify-between gap-3">
        <h1 className="text-2xl font-bold tracking-tight">공연</h1>
        {canRegister && (
          <Link href="/performances/new" className="inline-flex min-h-9 items-center rounded-lg bg-ink px-3 text-sm font-semibold text-paper">공연 올리기</Link>
        )}
      </div>
      <nav aria-label="공연 시기" className="mt-2 flex gap-5 border-b border-line">
        {TABS.map((tab) => (
          <Link key={tab.scope} href={tab.href} scroll={false} aria-current={tab === current ? 'page' : undefined}
            className={`inline-flex min-h-11 items-center ${tab === current ? 'font-bold shadow-[inset_0_-2px_var(--ink)]' : 'text-ink-faint'}`}>
            {tab.label}
          </Link>
        ))}
      </nav>
      {/* 시기가 바뀌면 목록을 처음부터 새로 시작한다. */}
      <ScopeList key={current.scope} scope={current.scope} href={current.href} />
    </PageContainer>
  );
}
