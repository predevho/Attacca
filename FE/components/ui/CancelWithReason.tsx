'use client';

import { useEffect, useId, useRef, useState } from 'react';
import { Button } from '@/components/ui/Button';
import { INPUT_CLASS } from '@/components/ui/Field';

const MAX_LENGTH = 500;
const OUTLINED = 'mt-2 min-h-11 rounded-lg border border-line px-4 text-sm disabled:opacity-50';

type CancelWithReasonProps = {
  /** 버튼 글자. 예: "참여 취소" */
  label: string;
  /** 같은 버튼이 여럿일 때 무엇을 취소하는지 읽어 주는 이름. */
  target: string;
  /** 사유를 받아 볼 상대. */
  reader: string;
  pending: boolean;
  /** 다른 일을 처리하는 중이라 누를 수 없다. */
  locked: boolean;
  onCancel: (reason: string) => void;
  buttonClass?: string;
  formClass?: string;
};

/** 여러 사람의 일정이 걸린 약속을 취소한다. 사유를 꼭 받는다. */
export function CancelWithReason({ label, target, reader, pending, locked, onCancel, buttonClass = OUTLINED, formClass = 'mt-3' }: CancelWithReasonProps) {
  const [open, setOpen] = useState(false);
  const [reason, setReason] = useState('');
  const [missing, setMissing] = useState(false);
  const inputRef = useRef<HTMLTextAreaElement | null>(null);
  const formRef = useRef<HTMLFormElement | null>(null);
  const openButtonRef = useRef<HTMLButtonElement | null>(null);
  const wasOpenRef = useRef(false);
  const id = useId();

  useEffect(() => {
    if (open) {
      inputRef.current?.focus({ preventScroll: true });
      formRef.current?.scrollIntoView?.({ block: 'nearest' });
    } else if (wasOpenRef.current) {
      openButtonRef.current?.focus();
    }
    wasOpenRef.current = open;
  }, [open]);

  function submit(event: React.FormEvent) {
    event.preventDefault();
    if (pending || locked) return;
    if (!reason.trim()) {
      setMissing(true);
      inputRef.current?.focus();
      return;
    }
    onCancel(reason.trim());
  }

  if (!open) {
    return (
      <button ref={openButtonRef} type="button" onClick={() => setOpen(true)} disabled={locked} aria-label={`${target} ${label}`}
        className={buttonClass}>{label}</button>
    );
  }
  return (
    <form ref={formRef} onSubmit={submit} noValidate aria-label={`${target} ${label}`} className={formClass}>
      <label htmlFor={id} className="font-semibold">취소 사유</label>
      <p id={`${id}-hint`} className="mt-1 text-sm text-ink-muted">{reader}에게 그대로 보입니다. 취소하면 되돌릴 수 없습니다.</p>
      <textarea
        ref={inputRef}
        id={id}
        value={reason}
        maxLength={MAX_LENGTH}
        readOnly={pending}
        aria-required
        aria-invalid={missing || undefined}
        aria-describedby={`${id}-hint${missing ? ` ${id}-error` : ''}`}
        onChange={(event) => { setReason(event.target.value); setMissing(false); }}
        className={`${INPUT_CLASS} mt-2 h-24`}
      />
      {missing && <p id={`${id}-error`} role="alert" className="text-sm text-danger">취소 사유를 입력해 주세요.</p>}
      <div className="mt-2 flex gap-2">
        <Button type="submit" loading={pending} disabled={locked} className="min-h-11 flex-1">{pending ? '취소하는 중' : `${label}하기`}</Button>
        <Button type="button" variant="secondary" onClick={() => setOpen(false)} disabled={pending} className="min-h-11 px-5">닫기</Button>
      </div>
    </form>
  );
}
