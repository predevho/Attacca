'use client';

import { useState } from 'react';
import Link from 'next/link';
import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import { ExternalLinks } from '@/components/verification/ExternalLinks';
import { fullDateTime } from '@/lib/time/kst';
import { useNow } from '@/lib/useNow';
import { usableCode, validateReason } from '@/lib/verification/logic';
import type { Application } from '@/lib/verification/types';

const MAX_LENGTH = 500;
type Mode = 'approve' | 'reject' | 'revoke';
const FORM: Record<Mode, { label: string; hint: string; submit: string }> = {
  approve: { label: '확인한 내용', hint: '어느 주소에서 코드를 봤는지 적어 주세요. 신청자에게는 보이지 않습니다.', submit: '승인하기' },
  reject: { label: '거절 사유', hint: '신청자에게 그대로 보입니다.', submit: '거절하기' },
  revoke: { label: '철회 사유', hint: '회원에게 그대로 보입니다.', submit: '철회하기' },
};

type ApplicationReviewItemProps = {
  application: Application;
  /** 다른 신청을 처리하는 중이면 누를 수 없다. */
  busy: boolean;
  /** 관리자가 본 코드를 함께 보낸다. 그 사이 코드가 바뀌었으면 서버가 승인하지 않는다. */
  onApprove: (ownershipCode: string, checkedEvidence: string) => void;
  onReject: (reason: string) => void;
  onRevoke: (reason: string) => void;
};

/** 관리자가 보는 인증 신청 하나. */
export function ApplicationReviewItem({ application, busy, onApprove, onReject, onRevoke }: ApplicationReviewItemProps) {
  const { applicant, memberId, statement, evidenceUrls, status, decisionReason, checkedEvidence, createdAt, decidedAt } = application;
  const code = usableCode(application, useNow());
  const name = applicant?.nickname ?? `회원 #${memberId}`;
  const [mode, setMode] = useState<Mode | null>(null);
  const [text, setText] = useState('');
  const [error, setError] = useState<string | undefined>();

  function open(next: Mode) {
    setMode(next);
    setText('');
    setError(undefined);
  }

  function submit(event: React.FormEvent) {
    event.preventDefault();
    if (busy || !mode) return;
    const problem = mode === 'approve' ? (text.trim() ? undefined : '무엇을 확인했는지 적어 주세요.') : validateReason(text) ?? undefined;
    setError(problem);
    if (problem) return;
    if (mode === 'approve') { if (code) onApprove(code.code, text.trim()); }
    else if (mode === 'reject') onReject(text.trim());
    else onRevoke(text.trim());
  }

  return (
    <li className="border-b border-line py-5">
      <h2 className="break-words font-semibold">{name}{applicant && <span className="ml-1 text-[13px] font-normal text-ink-muted">#{memberId}</span>}</h2>
      <p className="mt-1 text-[13px] text-ink-muted">{fullDateTime(createdAt)} 신청{decidedAt && ` · ${fullDateTime(decidedAt)} 처리`}</p>
      {applicant && <Link href={`/members/${memberId}`} className="inline-flex min-h-11 items-center text-sm font-semibold underline underline-offset-4">프로필 보기</Link>}
      {statement && <p className="mt-1 whitespace-pre-wrap leading-relaxed wrap-anywhere">{statement}</p>}
      {evidenceUrls.length > 0 && <div className="mt-2 text-sm"><ExternalLinks urls={evidenceUrls} /></div>}
      {decisionReason && <p className="mt-2 whitespace-pre-wrap text-sm wrap-anywhere">회원에게 남긴 말: {decisionReason}</p>}
      {checkedEvidence && <p className="mt-2 whitespace-pre-wrap text-sm wrap-anywhere">확인한 내용: {checkedEvidence}</p>}
      {status === 'PENDING' && (code
        ? <p className="mt-3 text-sm">신청자의 계정에 이 코드가 있는지 확인하세요: <b className="select-all whitespace-nowrap font-mono">{code.code}</b> <span className="text-ink-muted">({fullDateTime(code.expiresAt)}까지)</span></p>
        : <p className="mt-3 text-sm text-warning">{application.ownershipCode ? '코드의 기한이 지났습니다.' : '아직 코드를 받지 않았습니다.'} 신청자가 새 코드를 받아야 승인할 수 있습니다.</p>)}
      {mode ? (
        <form onSubmit={submit} noValidate aria-label={`${name} ${FORM[mode].submit}`} className="mt-3 max-w-lg">
          <Field label={FORM[mode].label} hint={FORM[mode].hint} error={error}>
            <textarea key={mode} autoFocus value={text} maxLength={MAX_LENGTH} readOnly={busy} aria-required
              onChange={(event) => { setText(event.target.value); setError(undefined); }} className={`${INPUT_CLASS} h-24`} />
          </Field>
          <div className="mt-3 flex gap-2">
            <Button type="submit" variant={mode === 'approve' ? 'primary' : 'danger'} disabled={busy || (mode === 'approve' && !code)} className="min-h-11 px-4">{FORM[mode].submit}</Button>
            <Button type="button" variant="secondary" disabled={busy} onClick={() => setMode(null)} className="min-h-11 px-4">닫기</Button>
          </div>
        </form>
      ) : (
        <div className="mt-3 flex gap-2 empty:hidden">
          {status === 'PENDING' && code && <Button type="button" disabled={busy} aria-label={`${name} 승인`} onClick={() => open('approve')} className="min-h-11 px-4">승인</Button>}
          {status === 'PENDING' && <Button type="button" variant="secondary" disabled={busy} aria-label={`${name} 거절`} onClick={() => open('reject')} className="min-h-11 px-4">거절</Button>}
          {status === 'APPROVED' && <Button type="button" variant="secondary" disabled={busy} aria-label={`${name} 철회`} onClick={() => open('revoke')} className="min-h-11 px-4">철회</Button>}
        </div>
      )}
    </li>
  );
}
