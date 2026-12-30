'use client';

import { useCallback, useState } from 'react';
import Link from 'next/link';
import { PageContainer } from '@/components/layout/PageContainer';
import { ApplicationRow } from '@/components/recruitment/ApplicationRow';
import { BackLink } from '@/components/ui/BackLink';
import { EmptyState } from '@/components/ui/EmptyState';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { ListTail } from '@/components/ui/ListTail';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { loginHref } from '@/lib/auth/loginHref';
import { getBff } from '@/lib/api';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import type { CursorPage } from '@/lib/feed/types';
import { useInfiniteList } from '@/lib/feed/useInfiniteList';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import type { Application } from '@/lib/recruitment/types';
import { useApplicationActions } from '@/lib/recruitment/useApplicationActions';
import { useInstrumentOptions } from '@/lib/recruitment/useInstrumentOptions';

export default function MyApplicationsPage() {
  const { me, failed } = useRequireMe();
  return (
    <PageContainer width="narrow" className="pb-8 pt-2 md:pt-6">
      <BackLink href="/recruitments">구인</BackLink>
      <h1 className="mb-3 text-2xl font-bold tracking-tight">내 지원</h1>
      {failed ? <LoadFailed /> : me ? <MyApplications key={me.id} account={me.id} /> : <ListSkeleton rows={3} />}
    </PageContainer>
  );
}

/** 누구의 지원인지 확인된 뒤에 그린다. 모르고 읽으면 다른 탭에서 바꾼 계정의 지원이 섞인다. */
function MyApplications({ account }: { account: number }) {
  const moveTo = useMoveFromHere();
  const { options } = useInstrumentOptions();
  const [justCanceled, setJustCanceled] = useState<number | null>(null);

  const fetchPage = useCallback(async (cursor: string | null) => {
    const r = await getBff<CursorPage<Application, string>>(`/api/bff/recruitments/applications/me${cursor === null ? '' : `?cursor=${cursor}`}`, account);
    if (r.status === 401) moveTo(loginHref());
    return r.ok && r.data ? r.data : null;
  }, [moveTo, account]);
  const list = useInfiniteList<Application, string>(fetchPage);

  const { pendingId, error, act } = useApplicationActions({ list, fetchPage, account });

  if (!list.loaded) {
    return list.error
      ? <LoadFailed message="지원 목록을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요." onRetry={list.retry} />
      : <ListSkeleton rows={3} />;
  }
  if (list.items.length === 0) {
    return (
      <EmptyState title="아직 지원한 공고가 없습니다"
        action={<Link href="/recruitments" className="inline-flex min-h-11 items-center font-semibold text-brand">모집 중인 공고 보기</Link>} />
    );
  }
  return (
    <>
      <ul className="border-b border-line">
        {list.items.map((a) => (
          <ApplicationRow
            key={a.id}
            application={a}
            options={options}
            pending={pendingId === a.id}
            locked={pendingId !== null && pendingId !== a.id}
            error={error?.id === a.id ? error.message : undefined}
            justCanceled={justCanceled === a.id}
            onWithdraw={(id) => act(id, 'withdraw')}
            onCancel={async (id, reason) => { if (await act(id, 'cancel', { reason })) setJustCanceled(id); }}
          />
        ))}
      </ul>
      <ListTail {...list} />
    </>
  );
}
