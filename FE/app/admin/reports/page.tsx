'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { AdminPageFrame } from '@/components/admin/AdminPageFrame';
import { EmptyState } from '@/components/ui/EmptyState';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { ListTail } from '@/components/ui/ListTail';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { getBff } from '@/lib/api';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import type { CursorPage } from '@/lib/feed/types';
import { useInfiniteList } from '@/lib/feed/useInfiniteList';
import { STATE_LABEL, type ReportCaseSummary } from '@/lib/report/types';
import { fullDateTime } from '@/lib/time/kst';

const TITLE = '신고 처리';
type View = 'open' | 'hidden';
const VIEWS: { key: View; label: string; empty: string; at: string }[] = [
  { key: 'open', label: '처리할 신고', empty: '처리할 신고가 없습니다', at: '첫 신고' },
  { key: 'hidden', label: '숨긴 것', empty: '숨긴 것이 없습니다', at: '숨긴 때' },
];

type Row = ReportCaseSummary & { id: number };

function CaseList({ view, account }: { view: View; account: number }) {
  const { empty, at } = VIEWS.find(({ key }) => key === view)!;
  const fetchPage = useCallback(async (cursor: number | null) => {
    const r = await getBff<CursorPage<ReportCaseSummary>>(`/api/bff/admin/reports/${view}${cursor === null ? '' : `?cursor=${cursor}`}`, account);
    return r.ok && r.data ? { ...r.data, items: r.data.items.map((item) => ({ ...item, id: item.targetId })) } : null;
  }, [view, account]);
  const list = useInfiniteList<Row>(fetchPage);

  if (!list.loaded) return list.error ? <LoadFailed onRetry={list.retry} /> : <ListSkeleton rows={3} />;
  if (list.items.length === 0) return <EmptyState title={empty} />;
  return (
    <>
      <ul className="border-b border-line">
        {list.items.map((row) => (
          <li key={row.id} className="relative border-t border-line py-4 hover:bg-surface-muted/50">
            <p className="text-sm">
              <span className={row.state === 'HIDDEN' ? 'font-semibold text-danger' : 'text-ink-muted'}>공연 · {STATE_LABEL[row.state]}</span>
              {row.openCount > 0 && <span className="font-semibold"> · 신고 {row.openCount}건</span>}
            </p>
            <h2 className="mt-1 break-words font-semibold">
              <Link href={`/admin/reports/${row.targetType}/${row.targetId}`} className="after:absolute after:inset-0">{row.title}</Link>
            </h2>
            <p className="mt-1 text-[13px] text-ink-muted">{at} {fullDateTime(row.at)}</p>
          </li>
        ))}
      </ul>
      <ListTail {...list} />
    </>
  );
}

export default function AdminReportsPage() {
  const router = useRouter();
  const { me, failed } = useRequireMe();
  const [view, setView] = useState<View>('open');

  useEffect(() => { if (me && me.role !== 'ADMIN') router.push('/'); }, [me, router]);

  if (failed) return <AdminPageFrame title={TITLE}><div className="mt-6"><LoadFailed /></div></AdminPageFrame>;
  if (me?.role !== 'ADMIN') return <AdminPageFrame title={TITLE}><div className="mt-6"><ListSkeleton rows={3} /></div></AdminPageFrame>;
  return (
    <AdminPageFrame title={TITLE} description="먼저 신고된 것부터 보입니다. 숨기거나 되돌리면 올린 회원에게 사유를 알립니다.">
      <div className="mb-4 mt-6 flex gap-2" role="group" aria-label="보기">
        {VIEWS.map(({ key, label }) => (
          <button key={key} type="button" aria-pressed={view === key} onClick={() => setView(key)}
            className={`min-h-11 cursor-pointer rounded-full px-4 text-sm focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus ${view === key ? 'bg-ink font-semibold text-paper' : 'bg-surface-muted text-ink-muted'}`}>
            {label}
          </button>
        ))}
      </div>
      <CaseList key={`${view}:${me.id}`} view={view} account={me.id} />
    </AdminPageFrame>
  );
}
