'use client';

import { useEffect, useRef } from 'react';
import type { CancelParty, Cancellation } from '@/lib/recruitment/types';
import { fullDateTime } from '@/lib/time/kst';

const PARTY_NAME: Record<CancelParty, string> = { APPLICANT: '지원자', AUTHOR: '작성자' };

type CancellationNoticeProps = {
  cancellation: Cancellation;
  /** 이 화면을 보는 쪽. 내가 취소한 것과 상대가 취소한 것을 다르게 쓴다. */
  viewer: CancelParty;
  /** 방금 이 화면에서 취소했다. 취소 폼이 사라지므로 초점을 여기로 옮긴다. */
  focusOnShow?: boolean;
};

/** 수락된 뒤 취소된 지원에, 누가 언제 왜 취소했는지 보여준다. */
export function CancellationNotice({ cancellation, viewer, focusOnShow = false }: CancellationNoticeProps) {
  const ref = useRef<HTMLDivElement | null>(null);
  const mine = cancellation.by === viewer;

  useEffect(() => { if (focusOnShow) ref.current?.focus(); }, [focusOnShow]);

  return (
    <div ref={ref} tabIndex={-1} className="mt-3 rounded-lg bg-surface-muted p-4 text-sm">
      <p className={`font-semibold ${mine ? '' : 'text-danger'}`}>{mine ? '내가' : `${PARTY_NAME[cancellation.by]}가`} 참여를 취소했습니다.</p>
      <p className="mt-1 whitespace-pre-wrap break-words leading-relaxed">{cancellation.reason}</p>
      <p className="mt-1 text-[13px] text-ink-muted">{fullDateTime(cancellation.canceledAt)}</p>
    </div>
  );
}
