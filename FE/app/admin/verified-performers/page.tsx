'use client';

import { useCallback, useEffect, useState } from 'react';
import { useRouter } from 'next/navigation';
import { AdminPageFrame } from '@/components/admin/AdminPageFrame';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { SectionFailed } from '@/components/ui/SectionFailed';
import { ApplicationReviewItem } from '@/components/verification/ApplicationReviewItem';
import { GrantForm } from '@/components/verification/GrantForm';
import { getBff, postBff } from '@/lib/api';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import { failureMessage } from '@/lib/failureMessage';
import type { CursorPage } from '@/lib/feed/types';
import { useInfiniteList } from '@/lib/feed/useInfiniteList';
import { toGrantRequest } from '@/lib/verification/logic';
import type { Application, GrantFormValues, VerificationStatus } from '@/lib/verification/types';

const PATH = '/api/bff/admin/verified-performers';
const TITLE = '인증 연주자 심사';
const TABS: { key: VerificationStatus; label: string }[] = [
  { key: 'PENDING', label: '심사 중' },
  { key: 'APPROVED', label: '승인됨' },
  { key: 'REJECTED', label: '거절됨' },
  { key: 'REVOKED', label: '철회됨' },
];

/** 다시 읽을 때는 부모가 key를 바꿔 새로 연다. */
function ReviewList({ status, account, busy, onDecide }: {
  status: VerificationStatus;
  account: number;
  busy: boolean;
  onDecide: (path: string, done: string, body: unknown) => void;
}) {
  const fetchPage = useCallback(async (cursor: number | null) => {
    const r = await getBff<CursorPage<Application>>(`${PATH}/applications?status=${status}${cursor === null ? '' : `&cursor=${cursor}`}`, account);
    return r.ok && r.data ? r.data : null;
  }, [status, account]);
  const { items, isLoading, error, loaded, hasMore, sentinelRef, retry } = useInfiniteList<Application>(fetchPage);

  return (
    <>
      <ul>
        {items.map((application) => {
          const path = `${PATH}/applications/${application.id}`;
          const name = application.applicant?.nickname ?? `회원 #${application.memberId}`;
          return (
            <ApplicationReviewItem key={application.id} application={application} busy={busy}
              onApprove={(ownershipCode, checkedEvidence) => onDecide(`${path}/approve`, `‘${name}’ 신청을 승인했습니다.`, { ownershipCode, checkedEvidence })}
              onReject={(reason) => onDecide(`${path}/reject`, `‘${name}’ 신청을 거절했습니다.`, { reason })}
              onRevoke={(reason) => onDecide(`${path}/revoke`, `‘${name}’ 인증을 철회했습니다.`, { reason })} />
          );
        })}
      </ul>
      {error && <SectionFailed what="신청 목록" onRetry={retry} />}
      {isLoading && <ListSkeleton rows={2} />}
      {hasMore && <div ref={sentinelRef} className="h-8" />}
      {loaded && items.length === 0 && <p className="py-10 text-center text-ink-muted">해당하는 신청이 없습니다.</p>}
    </>
  );
}

export default function AdminVerifiedPerformersPage() {
  const router = useRouter();
  const { me, failed } = useRequireMe();
  const [status, setStatus] = useState<VerificationStatus>('PENDING');
  const [version, setVersion] = useState(0);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ text: string; failed: boolean } | null>(null);

  useEffect(() => { if (me && me.role !== 'ADMIN') router.push('/'); }, [me, router]);

  async function decide(path: string, done: string, body: unknown): Promise<boolean> {
    if (busy || !me) return false;
    setBusy(true);
    setMessage(null);
    const r = await postBff(path, body, me.id);
    setBusy(false);
    setMessage(r.ok ? { text: done, failed: false } : { text: failureMessage(r, '처리하지 못했습니다. 다시 시도해 주세요.'), failed: true });
    // 409는 그 사이 신청자가 코드를 새로 받았거나 다른 관리자가 처리한 것이다. 목록을 다시 읽어야 한다.
    if (r.ok || r.status === 409) setVersion((n) => n + 1);
    return r.ok;
  }

  if (failed) return <AdminPageFrame title={TITLE}><div className="mt-6"><LoadFailed /></div></AdminPageFrame>;
  if (me?.role !== 'ADMIN') return <AdminPageFrame title={TITLE}><div className="mt-6"><ListSkeleton rows={3} /></div></AdminPageFrame>;

  return (
    <AdminPageFrame title={TITLE} description="신청자가 적은 계정에 코드가 올라왔는지 확인하고 승인합니다.">
      <div className="mt-6">
        <GrantForm busy={busy} onGrant={(values: GrantFormValues) => decide(`${PATH}/grant`, '인증 연주자로 지정했습니다.', toGrantRequest(values))} />
      </div>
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
        <ReviewList key={`${status}:${version}:${me.id}`} status={status} account={me.id} busy={busy} onDecide={(...args) => void decide(...args)} />
      </div>
    </AdminPageFrame>
  );
}
