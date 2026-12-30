'use client';

import { useCallback } from 'react';
import { ApplicantList } from '@/components/recruitment/ApplicantList';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { ListTail } from '@/components/ui/ListTail';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { getBff } from '@/lib/api';
import type { CursorPage } from '@/lib/feed/types';
import { useInfiniteList } from '@/lib/feed/useInfiniteList';
import type { Application, InstrumentOption, PublicPosting } from '@/lib/recruitment/types';
import { useApplicationActions } from '@/lib/recruitment/useApplicationActions';

type ApplicantSectionProps = {
  posting: PublicPosting;
  options: InstrumentOption[];
  account: number;
  /** 수락하거나 취소하면 파트별 확정 인원이 바뀌므로 공고를 다시 읽는다. */
  refreshPosting: () => Promise<boolean>;
};

/** 작성자에게만 보이는 지원자 목록. 작성자로 확인된 뒤에 그려야 한다(다른 회원은 서버가 403으로 막는다). */
export function ApplicantSection({ posting, options, account, refreshPosting }: ApplicantSectionProps) {
  const fetchPage = useCallback(async (cursor: string | null) => {
    const r = await getBff<CursorPage<Application, string>>(`/api/bff/recruitments/${posting.id}/applications${cursor === null ? '' : `?cursor=${cursor}`}`, account);
    return r.ok && r.data ? r.data : null;
  }, [posting.id, account]);
  const list = useInfiniteList<Application, string>(fetchPage);
  const { pendingId, error, act } = useApplicationActions({ list, fetchPage, account, onChanged: refreshPosting });

  return (
    <section aria-labelledby="applicants-title" className="mt-8 pb-8">
      <h2 id="applicants-title" className="mb-2 text-lg font-bold">지원자</h2>
      {!list.loaded ? (
        list.error ? <LoadFailed message="지원자 목록을 불러오지 못했습니다." onRetry={list.retry} /> : <ListSkeleton rows={2} />
      ) : (
        <>
          <ApplicantList
            applications={list.items}
            options={options}
            fullParts={posting.parts.filter((p) => p.full).map((p) => p.instrument)}
            pendingId={pendingId}
            error={error}
            onAccept={(id) => act(id, 'accept')}
            onReject={(id) => act(id, 'reject')}
            onCancel={(id, reason) => act(id, 'cancel', { reason })}
          />
          <ListTail {...list} />
        </>
      )}
    </section>
  );
}
