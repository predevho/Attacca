'use client';

import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { AdminPageFrame } from '@/components/admin/AdminPageFrame';
import { DecisionForm, type Drafts } from '@/components/report/DecisionForm';
import { BackLink } from '@/components/ui/BackLink';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { postBff } from '@/lib/api';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import { failureMessage } from '@/lib/failureMessage';
import { ACTION_LABEL, REASONS, STATE_LABEL, type DecisionAction, type ReportCase } from '@/lib/report/types';
import { fullDateTime } from '@/lib/time/kst';
import { useLoad } from '@/lib/useLoad';

const TITLE = '신고 처리';
const reasonLabel = (value: string) => REASONS.find((reason) => reason.value === value)?.label ?? value;

function CaseDetail({ path, account }: { path: string; account: number }) {
  // 처리할 때마다 새로 읽는다. 양식도 함께 처음으로 돌아간다.
  const [version, setVersion] = useState(0);
  const [busy, setBusy] = useState(false);
  const [drafts, setDrafts] = useState<Drafts>({});
  const messageRef = useRef<HTMLParagraphElement | null>(null);
  const [message, setMessage] = useState<{ text: string; failed: boolean } | null>(null);
  const { data, status, code, retry } = useLoad<ReportCase>(path, String(version), account);

  // 누른 버튼이 사라지므로 결과로 초점을 옮긴다.
  useEffect(() => { if (message) messageRef.current?.focus(); }, [message]);

  async function decide(seen: ReportCase, action: DecisionAction) {
    if (busy) return;
    setBusy(true);
    setMessage(null);
    // 지금 보고 있는 상태를 함께 보낸다. 그 사이 바뀌었으면 서버가 처리하지 않는다.
    const r = await postBff(`${path}/decisions`, {
      action, reason: drafts[action]?.trim(), contentVersion: seen.contentVersion,
      lastDecisionId: seen.decisions[0]?.id ?? null, upToReportId: seen.reports.at(-1)?.id ?? null,
    }, account);
    setBusy(false);
    setMessage(r.ok ? { text: `처리했습니다: ${ACTION_LABEL[action]}`, failed: false } : { text: failureMessage(r, '처리하지 못했습니다. 다시 시도해 주세요.'), failed: true });
    if (r.ok) setDrafts({});
    if (r.ok || r.status === 409) setVersion((n) => n + 1);
  }

  return (
    <>
      <p ref={messageRef} tabIndex={-1} role={message?.failed ? 'alert' : 'status'} className={`mt-4 text-sm empty:hidden ${message?.failed ? 'text-danger' : 'text-success'}`}>{message?.text}</p>
      {status === 'loading' && <div className="mt-6"><ListSkeleton rows={3} /></div>}
      {status === 'failed' && (code === 404
        ? <p className="py-10 text-center text-ink-muted">없는 공연입니다.</p>
        : code === 403 ? <p className="py-10 text-center text-ink-muted">내가 올린 공연에 대한 신고입니다. 다른 관리자가 처리합니다.</p>
        : <div className="mt-6"><LoadFailed onRetry={retry} /></div>)}
      {data && (
        <CaseContent reportCase={data}>
          <DecisionForm key={version} reportCase={data} busy={busy} drafts={drafts}
            onDraft={(action, reason) => setDrafts((all) => ({ ...all, [action]: reason }))} onDecide={(action) => void decide(data, action)} />
        </CaseContent>
      )}
    </>
  );
}

/** children은 처리 양식이다. */
function CaseContent({ reportCase, children }: { reportCase: ReportCase; children: React.ReactNode }) {
  const { title, owner, state, openCount, reports, decisions, targetId } = reportCase;
  return (
    <>
      <section aria-labelledby="case-title" className="mt-6">
        <p className={`text-sm ${state === 'HIDDEN' ? 'font-semibold text-danger' : 'text-ink-muted'}`}>공연 · {STATE_LABEL[state]}</p>
        <h2 id="case-title" className="mt-1 break-words text-xl font-bold">{title}</h2>
        <p className="mt-1 text-sm text-ink-muted">올린 회원 {owner.nickname}</p>
        {state !== 'DELETED' && (
          <Link href={`/performances/${targetId}`} className="mt-1 inline-flex min-h-11 items-center text-sm font-semibold underline underline-offset-4">공연 보기</Link>
        )}
        {children}
      </section>

      <section aria-labelledby="reports-heading" className="mt-10">
        <h2 id="reports-heading" className="text-lg font-bold">처리할 신고 {openCount}건</h2>
        {openCount > reports.length && <p className="mt-1 text-sm text-ink-muted">먼저 온 {reports.length}건입니다. 처리하면 나머지가 보입니다.</p>}
        <ul className="mt-3 divide-y divide-line border-y border-line empty:hidden">
          {reports.map((report) => (
            <li key={report.id} className="py-4">
              <p className="font-semibold">{reasonLabel(report.reason)}</p>
              {report.description && <p className="mt-1 whitespace-pre-wrap leading-relaxed wrap-anywhere">{report.description}</p>}
              <p className="mt-1 text-[13px] text-ink-muted">{report.reporter.nickname} · {fullDateTime(report.createdAt)}</p>
              {report.changedSince && <p className="mt-1 text-sm font-semibold text-warning">신고한 뒤 공연 내용이 바뀌었습니다.</p>}
            </li>
          ))}
        </ul>
      </section>

      {decisions.length > 0 && (
        <section aria-labelledby="decisions-heading" className="mt-10">
          <h2 id="decisions-heading" className="text-lg font-bold">처리 이력</h2>
          <ul className="mt-3 divide-y divide-line border-y border-line">
            {decisions.map((decision) => (
              <li key={decision.id} className="py-4">
                <p className="font-semibold">{ACTION_LABEL[decision.action]}</p>
                <p className="mt-1 whitespace-pre-wrap leading-relaxed wrap-anywhere">{decision.reason}</p>
                <p className="mt-1 text-[13px] text-ink-muted">{decision.decidedBy.nickname} · {fullDateTime(decision.createdAt)}</p>
              </li>
            ))}
          </ul>
        </section>
      )}
    </>
  );
}

export default function AdminReportPage() {
  const router = useRouter();
  const { type, id } = useParams<{ type: string; id: string }>();
  const { me, failed } = useRequireMe();

  useEffect(() => { if (me && me.role !== 'ADMIN') router.push('/'); }, [me, router]);

  return (
    <AdminPageFrame title={TITLE} width="narrow" action={<BackLink href="/admin/reports">신고 목록</BackLink>}>
      {failed ? <div className="mt-6"><LoadFailed /></div> : me?.role !== 'ADMIN' ? <div className="mt-6"><ListSkeleton rows={3} /></div>
        : <CaseDetail path={`/api/bff/admin/reports/targets/${type}/${id}`} account={me.id} />}
    </AdminPageFrame>
  );
}
