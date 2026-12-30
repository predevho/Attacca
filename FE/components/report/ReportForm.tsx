'use client';

import { useEffect, useId, useRef, useState } from 'react';
import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import { postBff } from '@/lib/api';
import { failureMessage } from '@/lib/failureMessage';
import { REASONS, type ReportReason, type ReportTargetType } from '@/lib/report/types';

const MAX_LENGTH = 500;

type ReportFormProps = { targetType: ReportTargetType; targetId: number; /** 신고하는 회원. */ account: number };

/** 신고 버튼과 양식. 누구에게 무엇이 보이는지 보내기 전에 알린다. */
export function ReportForm({ targetType, targetId, account }: ReportFormProps) {
  const [open, setOpen] = useState(false);
  const [reason, setReason] = useState<ReportReason | null>(null);
  const [description, setDescription] = useState('');
  const [problem, setProblem] = useState<{ at: 'reason' | 'description'; text: string } | null>(null);
  const [sending, setSending] = useState(false);
  const [failed, setFailed] = useState<string | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const formRef = useRef<HTMLFormElement | null>(null);
  const openButtonRef = useRef<HTMLButtonElement | null>(null);
  const doneRef = useRef<HTMLParagraphElement | null>(null);
  const wasOpenRef = useRef(false);
  const id = useId();

  // 누른 버튼이 사라지므로 초점을 이어 준다.
  useEffect(() => {
    if (done) doneRef.current?.focus();
    else if (open) formRef.current?.querySelector('input')?.focus();
    else if (wasOpenRef.current) openButtonRef.current?.focus();
    wasOpenRef.current = open;
  }, [open, done]);

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    if (sending) return;
    const text = description.trim();
    if (!reason) {
      setProblem({ at: 'reason', text: '신고하는 이유를 골라 주세요.' });
      formRef.current?.querySelector('input')?.focus();
      return;
    }
    if (reason === 'OTHER' && !text) {
      setProblem({ at: 'description', text: '어떤 문제인지 설명을 적어 주세요.' });
      formRef.current?.querySelector('textarea')?.focus();
      return;
    }
    setSending(true);
    setFailed(null);
    const r = await postBff('/api/bff/reports', { targetType, targetId, reason, description: text || null }, account);
    setSending(false);
    if (r.ok) setDone('신고했습니다. 관리자가 확인합니다.');
    else setFailed(failureMessage(r, '신고하지 못했습니다. 다시 시도해 주세요.'));
  }

  if (done) return <p ref={doneRef} tabIndex={-1} role="status" className="mt-10 border-t border-line pt-4 text-sm text-ink-muted">{done}</p>;
  if (!open) {
    return (
      <div className="mt-10 border-t border-line pt-2">
        <button ref={openButtonRef} type="button" onClick={() => setOpen(true)} className="min-h-11 text-sm text-ink-muted hover:text-ink">이 공연 신고하기</button>
      </div>
    );
  }
  return (
    <form ref={formRef} onSubmit={submit} noValidate aria-label="공연 신고" className="mt-10 border-t border-line pt-5">
      <fieldset disabled={sending} aria-describedby={problem?.at === 'reason' ? `${id}-reason` : undefined}>
        <legend className="font-semibold">신고하는 이유</legend>
        <div className="mt-1">
          {REASONS.map(({ value, label }) => (
            <label key={value} className="flex min-h-11 cursor-pointer items-center gap-3">
              <input type="radio" name={`${id}-reason`} value={value} checked={reason === value} onChange={() => { setReason(value); setProblem(null); }} className="size-5 accent-brand" />
              {label}
            </label>
          ))}
        </div>
      </fieldset>
      {problem?.at === 'reason' && <p id={`${id}-reason`} role="alert" className="mt-1 text-sm text-danger">{problem.text}</p>}
      <div className="mt-4">
        <Field label="설명" optional={reason !== 'OTHER'} error={problem?.at === 'description' ? problem.text : undefined}
          hint="관리자만 봅니다. 공연을 올린 회원에게는 누가 신고했는지 알리지 않습니다.">
          <textarea value={description} maxLength={MAX_LENGTH} readOnly={sending} aria-required={reason === 'OTHER' || undefined}
            onChange={(event) => { setDescription(event.target.value); setProblem(null); }} className={`${INPUT_CLASS} h-24`} />
        </Field>
      </div>
      {failed && <p role="alert" className="mt-3 text-sm text-danger">{failed}</p>}
      <div className="mt-4 flex gap-2">
        <Button type="submit" loading={sending} className="min-h-11 px-5">신고하기</Button>
        <Button type="button" variant="secondary" disabled={sending} onClick={() => { setOpen(false); setProblem(null); setFailed(null); }} className="min-h-11 px-5">닫기</Button>
      </div>
    </form>
  );
}
