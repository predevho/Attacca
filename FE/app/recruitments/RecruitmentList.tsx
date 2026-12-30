'use client';

import { useCallback } from 'react';
import Link from 'next/link';
import { useRouter, useSearchParams } from 'next/navigation';
import { PageContainer } from '@/components/layout/PageContainer';
import { PostingRow } from '@/components/recruitment/PostingRow';
import { RegionSelect } from '@/components/recruitment/RegionSelect';
import { EmptyState } from '@/components/ui/EmptyState';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { ListTail } from '@/components/ui/ListTail';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { getBff } from '@/lib/api';
import type { CursorPage, Me } from '@/lib/feed/types';
import { useInfiniteList } from '@/lib/feed/useInfiniteList';
import { useListReturn } from '@/lib/navigation/useListReturn';
import { PAY_TYPES } from '@/lib/recruitment/conditions';
import { listHref, parseListQuery, searchParams, type ListQuery } from '@/lib/recruitment/listQuery';
import { useRegions } from '@/lib/recruitment/useRegions';
import { useInstrumentOptions } from '@/lib/recruitment/useInstrumentOptions';
import type { InstrumentOption, PublicPosting, RecruitmentScope } from '@/lib/recruitment/types';
import { useLoad } from '@/lib/useLoad';
import { useNow } from '@/lib/useNow';

const TABS: { scope: RecruitmentScope; label: string }[] = [
  { scope: 'OPEN', label: '모집 중' },
  { scope: 'CLOSED', label: '마감' },
  { scope: 'ALL', label: '전체' },
];

const EMPTY_TITLE: Record<RecruitmentScope, string> = {
  OPEN: '지금 모집 중인 공고가 없습니다',
  CLOSED: '마감된 공고가 없습니다',
  ALL: '올라온 공고가 없습니다',
};

const TEXT_LINK = 'inline-flex min-h-11 items-center font-semibold text-brand';

function PostingList({ query, options }: { query: ListQuery; options: InstrumentOption[] }) {
  const now = useNow();
  const { scope, part, region, pay } = query;
  const filtered = part !== '' || region !== '' || pay !== '';
  const fetchPage = useCallback(async (cursor: string | null) => {
    const r = await getBff<CursorPage<PublicPosting, string>>(`/api/bff/public/recruitments?${searchParams({ scope, part, region, pay }, cursor)}`);
    return r.ok && r.data ? r.data : null;
  }, [scope, part, region, pay]);

  const list = useInfiniteList<PublicPosting, string>(fetchPage);
  const { items, isLoading, error, loaded, hasMore, sentinelRef, retry } = list;
  const remember = useListReturn(listHref(query), list);

  if (!loaded) {
    return error
      ? <LoadFailed message="구인 목록을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요." onRetry={retry} />
      : <ListSkeleton />;
  }
  if (items.length === 0) {
    return (
      <EmptyState
        title={EMPTY_TITLE[scope]}
        description={filtered ? '조건을 줄이면 더 많은 공고를 볼 수 있습니다.' : undefined}
        action={filtered ? <Link href={listHref({ scope, part: '', region: '', pay: '' })} className={TEXT_LINK}>조건 모두 지우기</Link> : undefined}
      />
    );
  }
  return (
    <>
      <ul className="border-b border-line">
        {items.map((posting) => (
          <PostingRow key={posting.id} posting={posting} options={options} now={now} selectedPart={part} onOpen={remember} />
        ))}
      </ul>
      <ListTail isLoading={isLoading} error={error} hasMore={hasMore} sentinelRef={sentinelRef} retry={retry} />
    </>
  );
}

/** 거르는 조건 하나. 고른 조건은 색으로 구분한다. */
const filterClass = (on: boolean) => `min-h-10 min-w-0 max-w-full rounded-lg px-2 text-sm ${on ? 'border border-brand bg-brand/10 font-semibold text-brand' : 'border border-line bg-surface'}`;

/** 구인 목록 화면. 비회원도 본다. 조건은 주소에서 읽는다. */
export function RecruitmentList() {
  const router = useRouter();
  const query = parseListQuery(useSearchParams());
  const { scope, part, region, pay } = query;
  const { regions, retry: retryRegions } = useRegions();
  // 내 지원 링크를 보일지만 정한다. 비회원이거나 확인하지 못해도 목록은 보인다.
  const { data: me } = useLoad<Me>('/api/bff/me/identity');
  const { options, loaded: optionsLoaded, retry: retryOptions } = useInstrumentOptions();
  // 악기 목록을 아직 못 받았으면 주소의 파트가 틀렸다고 판단하지 않는다.
  const unknownPart = part !== '' && optionsLoaded && !options.some((o) => o.code === part);

  const filter = (change: Partial<ListQuery>) => router.push(listHref({ ...query, ...change }), { scroll: false });

  return (
    <PageContainer width="narrow" className="pb-8 pt-2 md:pt-6">
      <div className="flex min-h-11 items-center justify-between gap-3">
        <h1 className="text-2xl font-bold tracking-tight">구인</h1>
        <div className="flex items-center gap-3 text-sm">
          {me && <Link href="/recruitments/applications/me" className="inline-flex min-h-11 items-center text-ink-muted">내 지원</Link>}
          {/* 비회원이 누르면 로그인한 뒤 쓰는 화면으로 돌아온다. */}
          <Link href="/recruitments/new" className="inline-flex min-h-9 items-center rounded-lg bg-ink px-3 font-semibold text-paper">공고 올리기</Link>
        </div>
      </div>

      <nav aria-label="모집 상태" className="mt-2 flex gap-5">
          {TABS.map((tab) => (
            <Link
              key={tab.scope}
              href={listHref({ ...query, scope: tab.scope })}
              scroll={false}
              aria-current={tab.scope === scope ? 'page' : undefined}
              className={`inline-flex min-h-11 items-center ${tab.scope === scope ? 'font-bold shadow-[inset_0_-2px_var(--ink)]' : 'text-ink-faint'}`}
            >
              {tab.label}
            </Link>
          ))}
      </nav>
      <div role="group" aria-label="공고 조건" className="mb-3 mt-2 flex flex-wrap gap-2">
        <select
          aria-label="모집 파트"
          value={part}
          onChange={(e) => filter({ part: e.target.value })}
          className={filterClass(part !== '')}
        >
          <option value="">전체 파트</option>
          {/* 목록을 아직 못 받았어도 주소의 파트가 선택된 상태로 보이게 한다. */}
          {part && !options.some((o) => o.code === part) && <option value={part}>{part}</option>}
          {options.map((o) => <option key={o.code} value={o.code}>{o.label}</option>)}
        </select>
        <RegionSelect regions={regions} value={region} onChange={(code) => filter({ region: code })} emptyLabel="전체 지역" className={filterClass(region !== '')} />
        <select aria-label="보수" value={pay} onChange={(e) => filter({ pay: e.target.value as ListQuery['pay'] })} className={filterClass(pay !== '')}>
          <option value="">전체 보수</option>
          {PAY_TYPES.map((p) => <option key={p.value} value={p.value}>{p.label}</option>)}
        </select>
      </div>

      {retryOptions && (
        <p role="alert" className="flex flex-wrap items-center gap-x-3 text-sm text-ink-muted">
          파트 목록을 불러오지 못했습니다.
          <button type="button" onClick={retryOptions} className={TEXT_LINK}>파트 다시 불러오기</button>
        </p>
      )}

      {retryRegions && (
        <p role="alert" className="flex flex-wrap items-center gap-x-3 text-sm text-ink-muted">
          지역 목록을 불러오지 못했습니다.
          <button type="button" onClick={retryRegions} className={TEXT_LINK}>지역 다시 불러오기</button>
        </p>
      )}

      {unknownPart ? (
        <EmptyState
          title="없는 파트입니다"
          description="주소가 잘못되었을 수 있습니다."
          action={<Link href={listHref({ ...query, part: '' })} className={TEXT_LINK}>전체 파트 보기</Link>}
        />
      ) : (
        // 조건이 바뀌면 목록을 처음부터 새로 시작한다.
        <PostingList key={listHref(query)} query={query} options={options} />
      )}
    </PageContainer>
  );
}
