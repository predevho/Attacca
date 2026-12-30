'use client';

import { useEffect, useState } from 'react';
import { loginHref } from '@/lib/auth/loginHref';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { PageContainer } from '@/components/layout/PageContainer';
import { useParams } from 'next/navigation';
import { getBff, putBff } from '@/lib/api';
import { canEdit } from '@/lib/feed/logic';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import { toFormValues, toPostingRequest } from '@/lib/recruitment/logic';
import { PostingForm } from '@/components/recruitment/PostingForm';
import { useInstrumentOptions } from '@/lib/recruitment/useInstrumentOptions';
import { useRegions } from '@/lib/recruitment/useRegions';
import type { Posting, PostingFormValues } from '@/lib/recruitment/types';

export default function EditRecruitmentPage() {
  const moveTo = useMoveFromHere();
  const params = useParams<{ id: string }>();
  const id = params.id;

  const { me, failed: identityFailed } = useRequireMe();
  const [posting, setPosting] = useState<Posting | null>(null);
  const { options, retry: retryOptions } = useInstrumentOptions();
  const { regions, retry: retryRegions } = useRegions();
  const [submitting, setSubmitting] = useState(false);
  const [loadFailed, setLoadFailed] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    getBff<Posting>(`/api/bff/recruitments/${id}`).then((r) => {
      if (r.ok) setPosting(r.data as Posting);
      else if (r.status === 401) moveTo(loginHref());
      else if (r.status === 404) moveTo('/recruitments');
      else setLoadFailed(true);
    });
  }, [id, moveTo]);

  // 신원+공고 모두 로드된 뒤 작성자 아니면 상세로 되돌림.
  useEffect(() => {
    if (me && posting && !canEdit(me, posting.author.id)) moveTo(`/recruitments/${posting.id}`);
  }, [me, posting, moveTo]);

  async function submit(v: PostingFormValues, attachmentIds: number[]) {
    if (!posting || !me) return;
    setSubmitting(true);
    setError(null);
    const r = await putBff<Posting>(`/api/bff/recruitments/${posting.id}`, toPostingRequest(v, attachmentIds), me.id);
    // 상세로 넘어가는 동안 다시 보내지 않도록 실패했을 때만 푼다.
    if (r.ok) { moveTo(`/recruitments/${posting.id}`); return; }
    setSubmitting(false);
    setError(r.message ?? '저장하지 못했습니다. 다시 시도해 주세요.');
  }

  if (identityFailed || loadFailed) return <PageContainer width="narrow" className="mt-16"><LoadFailed /></PageContainer>;
  // 작성자로 확인된 뒤에 폼을 연다. 먼저 열면 신원 확인이 늦게 실패했을 때 입력한 내용이 사라진다.
  if (!posting || !me || !canEdit(me, posting.author.id)) return <PageContainer width="narrow" className="mt-16 text-sm text-ink-faint">불러오는 중...</PageContainer>;

  return (
    <PageContainer width="narrow" className="mt-8">
      <h1 className="mb-4 text-2xl font-bold">공고 수정</h1>
      <PostingForm account={me.id} options={options} regions={regions} onRetryRegions={retryRegions} currentRegion={posting.region} onRetryOptions={retryOptions} submitError={error} initial={toFormValues(posting)} existingAttachments={posting.attachments?.length ?? 0} submitting={submitting} submitLabel="저장" onSubmit={submit} />
    </PageContainer>
  );
}
