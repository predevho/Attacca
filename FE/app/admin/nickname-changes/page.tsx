'use client';

import { useCallback, useEffect, useState } from 'react';
import { useRouter } from 'next/navigation';
import { AdminPageFrame } from '@/components/admin/AdminPageFrame';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { SectionFailed } from '@/components/ui/SectionFailed';
import { NicknameChangeItem } from '@/components/verification/NicknameChangeItem';
import { getBff, postBff } from '@/lib/api';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import { failureMessage } from '@/lib/failureMessage';
import type { CursorPage } from '@/lib/feed/types';
import { useInfiniteList } from '@/lib/feed/useInfiniteList';
import type { NicknameChange, NicknameChangeStatus } from '@/lib/verification/nicknameChange';

const PATH = '/api/bff/admin/nickname-changes';
const TITLE = '닉네임 변경 심사';
const TABS: { key: NicknameChangeStatus; label: string }[] = [
  { key: 'PENDING', label: '심사 중' },
  { key: 'APPROVED', label: '승인됨' },
  { key: 'REJECTED', label: '거절됨' },
  { key: 'CANCELED', label: '취소됨' },
];

/** 다시 읽을 때는 부모가 key를 바꿔 새로 연다. */
function ChangeList({ status, account, busy, onDecide }: {
  status: NicknameChangeStatus;
  account: number;
  busy: boolean;
  onDecide: (path: string, done: string, body?: unknown) => void;
}) {
  const fetchPage = useCallback(async (cursor: number | null) => {
    const r = await getBff<CursorPage<NicknameChange>>(`${PATH}?status=${status}${cursor === null ? '' : `&cursor=${cursor}`}`, account);
    return r.ok && r.data ? r.data : null;
  }, [status, account]);
  const { items, isLoading, error, loaded, hasMore, sentinelRef, retry } = useInfiniteList<NicknameChange>(fetchPage);

  return (
    <>
      <ul>
        {items.map((change) => (
          <NicknameChangeItem key={change.id} change={change} busy={busy}
            onApprove={() => onDecide(`${PATH}/${change.id}/approve`, `‘${change.requestedNickname}’ 신청을 승인했습니다.`)}
            onReject={(reason) => onDecide(`${PATH}/${change.id}/reject`, `‘${change.requestedNickname}’ 신청을 거절했습니다.`, { reason })} />
        ))}
      </ul>
      {error && <SectionFailed what="신청 목록" onRetry={retry} />}
      {isLoading && <ListSkeleton rows={2} />}
      {hasMore && <div ref={sentinelRef} className="h-8" />}
      {loaded && items.length === 0 && <p className="py-10 text-center text-ink-muted">해당하는 신청이 없습니다.</p>}
    </>
  );
}

export default function AdminNicknameChangesPage() {
  const router = useRouter();
  const { me, failed } = useRequireMe();
  const [status, setStatus] = useState<NicknameChangeStatus>('PENDING');
  const [version, setVersion] = useState(0);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ text: string; failed: boolean } | null>(null);

  useEffect(() => { if (me && me.role !== 'ADMIN') router.push('/'); }, [me, router]);

  async function decide(path: string, done: string, body?: unknown) {
    if (busy || !me) return;
    setBusy(true);
    setMessage(null);
    const r = await postBff(path, body, me.id);
    setBusy(false);
    setMessage(r.ok ? { text: done, failed: false } : { text: failureMessage(r, '처리하지 못했습니다. 다시 시도해 주세요.'), failed: true });
    // 409는 그 사이 회원이 취소했거나 다른 관리자가 처리한 것이다. 목록을 다시 읽어야 한다.
    if (r.ok || r.status === 409) setVersion((n) => n + 1);
  }

  if (failed) return <AdminPageFrame title={TITLE}><div className="mt-6"><LoadFailed /></div></AdminPageFrame>;
  if (me?.role !== 'ADMIN') return <AdminPageFrame title={TITLE}><div className="mt-6"><ListSkeleton rows={3} /></div></AdminPageFrame>;

  return (
    <AdminPageFrame title={TITLE} description="인증 연주자가 신청한 이름입니다. 승인하면 바로 바뀌고 인증 표시는 유지됩니다.">
      <div className="mt-6 flex gap-2 overflow-x-auto pb-1" role="group" aria-label="신청 상태">
        {TABS.map(({ key, label }) => (
          <button key={key} type="button" aria-pressed={status === key} onClick={() => { setStatus(key); setMessage(null); }}
            className={`min-h-11 shrink-0 cursor-pointer rounded-full px-4 text-sm focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus ${status === key ? 'bg-ink font-semibold text-paper' : 'bg-surface-muted text-ink-muted'}`}>
            {label}
          </button>
        ))}
      </div>
      <p role={message?.failed ? 'alert' : 'status'} className={`mt-4 text-sm empty:hidden ${message?.failed ? 'text-danger' : 'text-success'}`}>{message?.text}</p>
      <div className="mt-2">
        <ChangeList key={`${status}:${version}:${me.id}`} status={status} account={me.id} busy={busy} onDecide={(...args) => void decide(...args)} />
      </div>
    </AdminPageFrame>
  );
}
