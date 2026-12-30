'use client';

import { useState } from 'react';
import Link from 'next/link';
import { CancelWithReason } from '@/components/ui/CancelWithReason';
import { deleteBff, postBff } from '@/lib/api';
import { canDelete, canEdit } from '@/lib/feed/logic';
import type { Me } from '@/lib/feed/types';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import { performancePhase } from '@/lib/performance/schedule';
import type { Performance } from '@/lib/performance/types';

const MANAGE = 'inline-flex min-h-11 items-center px-2 text-sm text-ink-muted hover:text-ink disabled:opacity-50';

type PerformanceManageProps = {
  performance: Performance;
  me: Me | null;
  now: Date;
  onCanceled: (performance: Performance) => void;
};

/** 주최자와 관리자가 쓰는 버튼. 취소한 공연은 삭제만 할 수 있다. */
export function PerformanceManage({ performance, me, now, onCanceled }: PerformanceManageProps) {
  const moveTo = useMoveFromHere();
  const [busy, setBusy] = useState<'cancel' | 'remove' | null>(null);
  const [error, setError] = useState<string | null>(null);

  if (!me || !canDelete(me, performance.organizer.id)) return null;
  // 화면을 연 뒤 다른 탭에서 계정이 바뀌었으면 처리하지 않는다.
  const account = me.id;
  const editable = canEdit(me, performance.organizer.id) && !performance.cancellation;
  // 이미 열린 공연은 취소할 일이 없다. 당일에는 시작 시각이 지났어도 취소를 알릴 수 있게 둔다.
  const cancelable = editable && performancePhase(performance.performedAt, now) !== 'past';

  function start(work: 'cancel' | 'remove') {
    setBusy(work);
    setError(null);
  }
  function fail(message: string) {
    setBusy(null);
    setError(message);
  }

  async function cancel(reason: string) {
    start('cancel');
    const r = await postBff<Performance>(`/api/bff/performances/${performance.id}/cancel`, { reason }, account);
    if (r.ok && r.data) { setBusy(null); onCanceled(r.data); }
    else fail(r.message ?? '취소하지 못했습니다. 다시 시도해 주세요.');
  }

  async function remove() {
    if (busy) return;
    const question = cancelable
      ? '이 공연을 삭제하시겠습니까? 삭제하면 예매한 사람도 이 공연을 볼 수 없고, 되돌릴 수 없습니다. 공연이 열리지 않게 됐다면 삭제 대신 취소를 써 주세요.'
      : '이 공연을 삭제하시겠습니까? 삭제하면 되돌릴 수 없습니다.';
    if (!window.confirm(question)) return;
    start('remove');
    const r = await deleteBff(`/api/bff/performances/${performance.id}`, account);
    if (r.ok) moveTo('/performances'); // 목록으로 떠나므로 그대로 잠가 둔다
    else fail(r.message ?? '삭제하지 못했습니다. 다시 시도해 주세요.');
  }

  return (
    <>
      <div role="group" aria-label="공연 관리" className="-ml-2 mt-1 flex flex-wrap">
        {editable && <Link href={`/performances/${performance.id}/edit`} className={MANAGE}>수정</Link>}
        {cancelable && (
          <CancelWithReason label="공연 취소" target={performance.title} reader="이 공연을 보는 모든 사람" pending={busy === 'cancel'}
            locked={busy === 'remove'} onCancel={cancel} buttonClass={MANAGE} formClass="order-last ml-2 mt-2 w-full" />
        )}
        <button type="button" onClick={remove} disabled={busy !== null} className={MANAGE}>{busy === 'remove' ? '삭제 중…' : '삭제'}</button>
      </div>
      {error && <p role="alert" className="mt-2 text-sm text-danger">{error}</p>}
    </>
  );
}
