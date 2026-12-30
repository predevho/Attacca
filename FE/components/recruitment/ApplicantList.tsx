'use client';

import { useState } from 'react';
import { AuthorBadge } from '@/components/feed/AuthorBadge';
import { CancelWithReason } from '@/components/ui/CancelWithReason';
import { CancellationNotice } from '@/components/recruitment/CancellationNotice';
import { MemberLink } from '@/components/ui/MemberLink';
import { labelOf } from '@/lib/recruitment/instruments';
import { applicationStatusLabel } from '@/lib/recruitment/logic';
import type { Application, InstrumentOption } from '@/lib/recruitment/types';
import type { ApplicationError } from '@/lib/recruitment/useApplicationActions';

type ApplicantListProps = {
  applications: Application[];
  options: InstrumentOption[];
  /** 인원이 다 찬 파트. 이 파트의 지원은 더 수락할 수 없다. */
  fullParts?: string[];
  /** 처리 중인 지원 id. 그동안 모든 버튼을 잠근다. */
  pendingId?: number | null;
  error?: ApplicationError | null;
  onAccept: (applicationId: number) => void;
  onReject: (applicationId: number) => void;
  /** 취소에 성공했으면 true. */
  onCancel: (applicationId: number, reason: string) => Promise<boolean>;
};

export function ApplicantList({ applications, options, fullParts = [], pendingId = null, error, onAccept, onReject, onCancel }: ApplicantListProps) {
  const [justCanceled, setJustCanceled] = useState<number | null>(null);

  if (applications.length === 0) {
    return <p className="py-6 text-sm text-ink-muted">아직 지원자가 없습니다.</p>;
  }
  return (
    <ul>
      {applications.map((a) => {
        const full = fullParts.includes(a.instrument);
        return (
          <li key={a.id} className="border-t border-line py-4">
            <div className="flex items-baseline justify-between gap-3">
              <MemberLink member={a.applicant}><AuthorBadge author={a.applicant} /></MemberLink>
              <span className={`shrink-0 text-sm ${a.status === 'ACCEPTED' ? 'font-semibold text-success' : 'text-ink-muted'}`}>{applicationStatusLabel(a.status)}</span>
            </div>
            <p className="mt-1 text-sm font-semibold text-brand">{labelOf(a.instrument, options)}</p>
            <p className="mt-1 whitespace-pre-wrap break-words text-[15px] leading-relaxed">{a.message}</p>
            {a.cancellation && <CancellationNotice cancellation={a.cancellation} viewer="AUTHOR" focusOnShow={justCanceled === a.id} />}
            {error?.id === a.id && <p role="alert" className="mt-2 text-sm text-danger">{error.message}</p>}
            {a.status === 'PENDING' && (
              <>
                <div className="mt-3 flex gap-2">
                  <button type="button" onClick={() => onAccept(a.id)} disabled={pendingId !== null || full} aria-label={`${a.applicant.nickname} 수락`}
                    className="min-h-11 rounded-lg bg-ink px-5 text-sm font-semibold text-paper disabled:opacity-50">수락</button>
                  <button type="button" onClick={() => onReject(a.id)} disabled={pendingId !== null} aria-label={`${a.applicant.nickname} 거절`}
                    className="min-h-11 rounded-lg border border-line px-5 text-sm disabled:opacity-50">거절</button>
                </div>
                {full && <p className="mt-2 text-[13px] text-ink-muted">이 파트는 인원이 모두 찼습니다. 공고에서 인원을 늘리면 수락할 수 있습니다.</p>}
              </>
            )}
            {a.status === 'ACCEPTED' && (
              <CancelWithReason
                label="수락 취소"
                target={a.applicant.nickname}
                reader="지원자"
                pending={pendingId === a.id}
                locked={pendingId !== null && pendingId !== a.id}
                onCancel={async (reason) => { if (await onCancel(a.id, reason)) setJustCanceled(a.id); }}
              />
            )}
          </li>
        );
      })}
    </ul>
  );
}
