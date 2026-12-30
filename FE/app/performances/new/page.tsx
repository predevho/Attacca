'use client';

import { PerformanceForm } from '@/components/performance/PerformanceForm';
import { PageContainer } from '@/components/layout/PageContainer';
import { BackLink } from '@/components/ui/BackLink';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { postBff } from '@/lib/api';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import type { Performance } from '@/lib/performance/types';

export default function NewPerformancePage() {
  const { me, failed: identityFailed } = useRequireMe();

  return (
    <PageContainer width="narrow" className="pt-2 md:pt-6">
      <BackLink href="/performances">공연</BackLink>
      <h1 className="mb-5 text-2xl font-bold tracking-tight">공연 올리기</h1>
      {identityFailed ? <LoadFailed /> : !me ? (
        <p role="status" className="py-10 text-center text-sm text-ink-faint">불러오는 중…</p>
      ) : (
        <>
          <p className="-mt-3 mb-5 text-sm text-ink-muted">로그인하지 않은 사람에게도 보입니다. 실제로 열리지 않는 공연은 관리자가 숨길 수 있습니다.</p>
          <PerformanceForm account={me.id} submitLabel="올리기" saveBody={(values) => postBff<Performance>('/api/bff/performances', values, me.id)} />
        </>
      )}
    </PageContainer>
  );
}
