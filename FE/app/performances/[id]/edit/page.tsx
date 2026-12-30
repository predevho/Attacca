'use client';

import { useEffect, useState } from 'react';
import { useParams } from 'next/navigation';
import { PageContainer } from '@/components/layout/PageContainer';
import { PerformanceForm } from '@/components/performance/PerformanceForm';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { loginHref } from '@/lib/auth/loginHref';
import { getBff, putBff } from '@/lib/api';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import { canEdit } from '@/lib/feed/logic';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import { toFormValues } from '@/lib/performance/logic';
import type { Performance } from '@/lib/performance/types';

export default function EditPerformancePage() {
  const moveTo = useMoveFromHere();
  const { id } = useParams<{ id: string }>();
  const { me, failed: identityFailed } = useRequireMe();
  const [performance, setPerformance] = useState<Performance | null>(null);
  const [loadFailed, setLoadFailed] = useState(false);

  useEffect(() => {
    getBff<Performance>(`/api/bff/performances/${id}`).then((r) => {
      if (r.ok) setPerformance(r.data as Performance);
      else if (r.status === 401) moveTo(loginHref());
      else if (r.status === 404) moveTo(`/performances/${id}`);
      else setLoadFailed(true);
    });
  }, [id, moveTo]);

  const allowed = me && performance ? canEdit(me, performance.organizer.id) && !performance.cancellation : null;

  // 주최자가 아니거나 취소한 공연이면 상세로 되돌린다.
  useEffect(() => {
    if (allowed === false) moveTo(`/performances/${id}`);
  }, [allowed, id, moveTo]);

  return (
    <PageContainer width="narrow" className="pt-2 md:pt-6">
      <h1 className="mb-5 mt-2 text-2xl font-bold tracking-tight">공연 수정</h1>
      {identityFailed || loadFailed ? <LoadFailed /> : !me || !performance || !allowed ? (
        // 주최자로 확인된 뒤에 폼을 연다. 먼저 열면 확인이 늦게 실패했을 때 입력한 내용이 사라진다.
        <p role="status" className="py-10 text-center text-sm text-ink-faint">불러오는 중…</p>
      ) : (
        <PerformanceForm account={me.id} initial={toFormValues(performance)} posterUrl={performance.posterImageUrl} submitLabel="저장"
          saveBody={(values) => putBff<Performance>(`/api/bff/performances/${id}`, values, me.id)} />
      )}
    </PageContainer>
  );
}
