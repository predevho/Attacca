'use client';

import { useState } from 'react';
import { useParams } from 'next/navigation';
import { PageContainer } from '@/components/layout/PageContainer';
import { BackLink } from '@/components/ui/BackLink';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { noticeLabel } from '@/lib/home/logic';
import type { PublicNotice } from '@/lib/home/types';
import { fullDateTime } from '@/lib/time/kst';
import { isHttpUrl } from '@/lib/url';
import { useLoad } from '@/lib/useLoad';

export default function PublicNoticePage() {
  const [coverFailed, setCoverFailed] = useState(false);
  const { id } = useParams<{ id: string }>();
  const { data: notice, status, code, retry } = useLoad<PublicNotice>(`/api/bff/public/notices/${id}`);

  return (
    <PageContainer width="narrow" className="pb-12 pt-2 md:pt-6">
      <BackLink href="/">홈</BackLink>
      {status === 'loading' && <p role="status" className="py-10 text-center text-sm text-ink-faint">불러오는 중…</p>}
      {status === 'failed' && (code === 404
        ? <p className="py-10 text-center text-ink-muted">삭제되었거나 없는 공지입니다.</p>
        : <LoadFailed message="공지를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요." onRetry={retry} />)}
      {notice && (
        <article className="mt-2">
          <p className="text-sm font-semibold text-brand">{noticeLabel(notice.type)}</p>
          <h1 className="mt-1 break-words text-2xl font-bold leading-snug tracking-tight">{notice.title}</h1>
          {(notice.scheduledAt || notice.place) && (
            <p className="mt-3 text-ink-muted">{[notice.scheduledAt && fullDateTime(notice.scheduledAt), notice.place].filter(Boolean).join(' · ')}</p>
          )}
          {notice.coverImageUrl && !coverFailed && (
            <img src={notice.coverImageUrl} alt="" onError={() => setCoverFailed(true)} className="mt-6 max-h-[60vh] max-w-full rounded-lg" />
          )}
          <p className="mt-7 whitespace-pre-wrap break-words leading-relaxed">{notice.content}</p>
          {notice.sourceName && (
            <p className="mt-8 border-t border-line pt-4 text-sm text-ink-muted">
              출처: {notice.sourceName}
              {notice.sourceUrl && isHttpUrl(notice.sourceUrl) && (
                <> <a href={notice.sourceUrl} target="_blank" rel="noopener noreferrer" className="inline-flex min-h-11 items-center font-semibold text-brand">원문 보기<span className="sr-only"> (새 창)</span><span aria-hidden="true">&nbsp;↗</span></a></>
              )}
            </p>
          )}
        </article>
      )}
    </PageContainer>
  );
}
