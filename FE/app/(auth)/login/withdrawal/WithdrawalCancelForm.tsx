'use client';

import { useState } from 'react';
import { AuthFrame } from '@/components/auth/AuthFrame';
import { Button } from '@/components/ui/Button';
import { postBff } from '@/lib/api';
import { authHref } from '@/lib/auth/authHref';
import { safeNext } from '@/lib/home/logic';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';

export function WithdrawalCancelForm({ next, ticketId, deadline }: { next: string | null; ticketId: string; deadline: string }) {
  const moveTo = useMoveFromHere();
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState<'cancel' | 'leave' | null>(null);

  async function cancel() {
    setError(null);
    setPending('cancel');
    const res = await postBff<{ restart?: string }>('/api/bff/withdrawal/cancel', { ticketId });
    // 화면이 바뀔 때까지 잠가 둔다.
    if (res.ok) {
      const restart = res.data?.restart;
      if (restart) moveTo(authHref('/login', next, { error: restart }), 'replace');
      else moveTo(safeNext(next), 'enter');
      return;
    }
    setPending(null);
    setError(res.message ?? '탈퇴를 취소하지 못했습니다. 다시 시도해 주세요.');
  }

  /** 취소할 수 있는 티켓을 지우고 나간다. 다시 취소하려면 로그인부터 해야 한다. */
  async function leave() {
    setError(null);
    setPending('leave');
    const res = await postBff('/api/bff/withdrawal/leave', { ticketId });
    if (res.ok) return moveTo('/', 'replace');
    setPending(null);
    setError(res.message ?? '나가지 못했습니다. 다시 시도해 주세요.');
  }

  return (
    <AuthFrame title="탈퇴를 신청한 계정입니다" lead={`${deadline}까지 취소할 수 있습니다. 그 뒤에는 계정과 개인정보를 되돌릴 수 없습니다.`}>
      {error && <p role="alert" className="mb-4 text-sm text-danger">{error}</p>}
      <Button type="button" loading={pending === 'cancel'} disabled={pending !== null} onClick={() => void cancel()} className="min-h-12 w-full">탈퇴 취소하고 로그인</Button>
      <p className="mt-4 text-sm">
        <button type="button" disabled={pending !== null} onClick={() => void leave()} className="inline-flex min-h-11 cursor-pointer items-center font-semibold underline underline-offset-4 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus disabled:cursor-not-allowed disabled:opacity-50">
          {pending === 'leave' ? '나가는 중' : '그대로 두고 나가기'}
        </button>
      </p>
    </AuthFrame>
  );
}
