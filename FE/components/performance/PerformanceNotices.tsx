'use client';

import { useEffect, useRef } from 'react';
import { performancePhase, scheduleHistory } from '@/lib/performance/schedule';
import type { Cancellation, Performance } from '@/lib/performance/types';
import { fullDateTime } from '@/lib/time/kst';

const BOX = 'rounded-lg bg-surface-muted p-4 text-sm';

type CanceledNoticeProps = {
  cancellation: Cancellation;
  /** 방금 이 화면에서 취소했다. 취소 폼이 사라지므로 초점을 여기로 옮긴다. */
  focusOnShow: boolean;
};

/** 취소된 공연임을 날짜보다 먼저 알린다. */
export function CanceledNotice({ cancellation, focusOnShow }: CanceledNoticeProps) {
  const ref = useRef<HTMLElement | null>(null);
  useEffect(() => { if (focusOnShow) ref.current?.focus(); }, [focusOnShow]);

  return (
    <section ref={ref} tabIndex={-1} aria-labelledby="canceled-heading" className={`mb-5 ${BOX}`}>
      <h2 id="canceled-heading" className="text-base font-bold text-danger">취소된 공연입니다</h2>
      <p className="mt-1 whitespace-pre-line break-words leading-relaxed">{cancellation.reason}</p>
      <p className="mt-1 text-[13px] text-ink-muted">{fullDateTime(cancellation.canceledAt)}에 취소</p>
      <p className="mt-3 border-t border-line pt-3">예매한 표의 환불은 예매처에 문의해 주세요.</p>
    </section>
  );
}

/** 관리자가 숨긴 공연임을 주최자와 관리자에게 알린다. 다른 사람은 이 화면을 볼 수 없다. */
export function HiddenNotice({ hiding }: { hiding: NonNullable<Performance['hiding']> }) {
  return (
    <section aria-labelledby="hidden-heading" className={`mb-5 ${BOX}`}>
      <h2 id="hidden-heading" className="text-base font-bold text-danger">관리자가 숨긴 공연입니다</h2>
      <p className="mt-1 whitespace-pre-line break-words leading-relaxed">{hiding.reason}</p>
      <p className="mt-1 text-[13px] text-ink-muted">{fullDateTime(hiding.hiddenAt)}에 숨김</p>
      <p className="mt-3 border-t border-line pt-3">지금은 주최자와 관리자만 볼 수 있습니다. 내용을 고쳐도 관리자가 다시 공개해야 다른 사람에게 보입니다.</p>
    </section>
  );
}

/** 일시나 장소가 바뀐 공연에 이전 일정을 보여 준다. */
export function ScheduleChangeNotice({ performance, now }: { performance: Performance; now: Date }) {
  const history = scheduleHistory(performance);
  if (history.length === 0) return null;
  const askSeller = !performance.cancellation && performancePhase(performance.performedAt, now) === 'upcoming';

  return (
    <section aria-labelledby="changed-heading" className={`mt-4 ${BOX}`}>
      <h2 id="changed-heading" className="font-bold">일정이 바뀌었습니다</h2>
      <ul className="mt-1">
        {history.map((change) => (
          <li key={change.changedAt} className="mt-1 leading-relaxed">
            <span className="text-ink-muted">이전: </span>{change.before}
            <span className="block text-[13px] text-ink-muted">{fullDateTime(change.changedAt)}에 변경</span>
          </li>
        ))}
      </ul>
      {askSeller && <p className="mt-3 border-t border-line pt-3">예매한 표의 변경과 환불은 예매처에 문의해 주세요.</p>}
    </section>
  );
}
