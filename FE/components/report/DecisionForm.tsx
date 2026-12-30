'use client';

import { useEffect, useRef, useState } from 'react';
import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import type { DecisionAction, ReportCase } from '@/lib/report/types';

const MAX_LENGTH = 500;
const CHOICE: Record<DecisionAction, { label: string; hint: string }> = {
  HIDE: { label: '숨기기', hint: '공연을 올린 회원에게 그대로 보입니다. 누가 신고했는지, 신고에 적힌 말은 쓰지 마세요.' },
  RESTORE: { label: '다시 공개하기', hint: '공연을 올린 회원에게 그대로 보입니다.' },
  DISMISS: { label: '문제없음', hint: '관리자만 봅니다. 신고만 닫고 공개 여부는 바꾸지 않습니다.' },
};

export type Drafts = Partial<Record<DecisionAction, string>>;

type DecisionFormProps = {
  reportCase: ReportCase;
  busy: boolean;
  /**
   * 처리마다 적던 사유. 화면을 새로 읽어도 남도록 밖에서 들고 있다. 관리자만 보는 사유가 작성자에게 보이는
   * 사유로 옮겨 가지 않게 처리마다 따로 둔다.
   */
  drafts: Drafts;
  onDraft: (action: DecisionAction, reason: string) => void;
  onDecide: (action: DecisionAction) => void;
};

function choicesFor({ state, openCount }: ReportCase): DecisionAction[] {
  const choices: DecisionAction[] = [];
  if (state === 'VISIBLE' && openCount > 0) choices.push('HIDE');
  if (state === 'HIDDEN') choices.push('RESTORE');
  if (openCount > 0) choices.push('DISMISS');
  return choices;
}

/** 지금 할 수 있는 처리만 보여 준다. 사유는 반드시 적는다. */
export function DecisionForm({ reportCase, busy, drafts, onDraft, onDecide }: DecisionFormProps) {
  const choices = choicesFor(reportCase);
  const [action, setAction] = useState<DecisionAction | null>(null);
  const [error, setError] = useState<string | undefined>();
  const choicesRef = useRef<HTMLDivElement | null>(null);
  const formRef = useRef<HTMLFormElement | null>(null);
  const closedRef = useRef<DecisionAction | null>(null);

  // 닫으면 양식을 연 버튼으로 돌아간다.
  useEffect(() => {
    if (action === null && closedRef.current) choicesRef.current?.querySelector<HTMLElement>(`[data-action="${closedRef.current}"]`)?.focus();
    closedRef.current = action;
  }, [action]);

  if (choices.length === 0) return <p className="mt-6 text-sm text-ink-muted">지금 처리할 것이 없습니다.</p>;
  if (action === null) {
    return (
      <div ref={choicesRef} role="group" aria-label="처리" className="mt-6 flex flex-wrap gap-2">
        {choices.map((choice) => (
          <Button key={choice} data-action={choice} type="button" variant={choice === 'DISMISS' ? 'secondary' : choice === 'HIDE' ? 'danger' : 'primary'}
            disabled={busy} onClick={() => setAction(choice)} className="min-h-11 px-4">{CHOICE[choice].label}</Button>
        ))}
      </div>
    );
  }

  const reason = drafts[action] ?? '';

  function submit(event: React.FormEvent) {
    event.preventDefault();
    if (busy || action === null) return;
    if (!reason.trim()) {
      setError('사유를 적어 주세요.');
      formRef.current?.querySelector('textarea')?.focus();
      return;
    }
    onDecide(action);
  }

  return (
    <form ref={formRef} onSubmit={submit} noValidate aria-label={CHOICE[action].label} className="mt-6 max-w-lg">
      <Field label={`${CHOICE[action].label} 사유`} hint={CHOICE[action].hint} error={error}>
        <textarea autoFocus value={reason} maxLength={MAX_LENGTH} readOnly={busy} aria-required
          onChange={(event) => { onDraft(action, event.target.value); setError(undefined); }} className={`${INPUT_CLASS} h-24`} />
      </Field>
      <div className="mt-3 flex gap-2">
        <Button type="submit" variant={action === 'HIDE' ? 'danger' : 'primary'} loading={busy} className="min-h-11 px-4">{CHOICE[action].label}</Button>
        <Button type="button" variant="secondary" disabled={busy} onClick={() => { setAction(null); setError(undefined); }} className="min-h-11 px-4">닫기</Button>
      </div>
    </form>
  );
}
