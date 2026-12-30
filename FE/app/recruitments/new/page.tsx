'use client';

import { useState } from 'react';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { PageContainer } from '@/components/layout/PageContainer';
import { postBff } from '@/lib/api';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import { toPostingRequest } from '@/lib/recruitment/logic';
import { PostingForm } from '@/components/recruitment/PostingForm';
import { useInstrumentOptions } from '@/lib/recruitment/useInstrumentOptions';
import { useRegions } from '@/lib/recruitment/useRegions';
import type { Posting, PostingFormValues } from '@/lib/recruitment/types';

export default function NewRecruitmentPage() {
  const moveTo = useMoveFromHere();
  const { options, retry: retryOptions } = useInstrumentOptions();
  const { regions, retry: retryRegions } = useRegions();
  const { me, failed: identityFailed } = useRequireMe();
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function submit(v: PostingFormValues, attachmentIds: number[]) {
    if (!me) return;
    setSubmitting(true);
    setError(null);
    const r = await postBff<Posting>('/api/bff/recruitments', toPostingRequest(v, attachmentIds), me.id);
    // 상세로 넘어가는 동안 다시 누르면 같은 공고가 또 올라가므로 실패했을 때만 푼다.
    if (r.ok && r.data) { moveTo(`/recruitments/${r.data.id}`); return; }
    setSubmitting(false);
    setError(r.message ?? '공고를 올리지 못했습니다. 다시 시도해 주세요.');
  }

  if (identityFailed) return <PageContainer width="narrow" className="mt-16"><LoadFailed /></PageContainer>;
  if (!me) return <PageContainer width="narrow" className="mt-16 text-sm text-ink-faint">불러오는 중...</PageContainer>;

  return (
    <PageContainer width="narrow" className="mt-8">
      <h1 className="mb-4 text-2xl font-bold">공고 올리기</h1>
      <PostingForm account={me.id} options={options} regions={regions} onRetryRegions={retryRegions} onRetryOptions={retryOptions} submitError={error} submitting={submitting} submitLabel="올리기" onSubmit={submit} />
    </PageContainer>
  );
}
