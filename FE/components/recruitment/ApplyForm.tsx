'use client';

import { useEffect, useId, useRef, useState } from 'react';
import { Button } from '@/components/ui/Button';
import { labelOf, partProgress } from '@/lib/recruitment/instruments';
import type { InstrumentOption, PostingPart } from '@/lib/recruitment/types';

const MAX_LENGTH = 1000;
const OPEN_PART = 'input[type="radio"]:not(:disabled)';

type ApplyFormProps = {
  /** 고를 파트. 고를 것이 없으면 비운다. */
  parts: PostingPart[];
  options: InstrumentOption[];
  /** 지원할 파트. 아직 고르지 않았으면 null. */
  instrument: string | null;
  onChoose: (instrument: string) => void;
  /** 취소했다가 다시 열어도 쓰던 글이 남도록 값은 바깥에서 갖는다. */
  message: string;
  onChange: (message: string) => void;
  submitting: boolean;
  /** 공고 상태를 확인하지 못해 보낼 수 없다. */
  blocked: boolean;
  /** 보내기 버튼 바로 위에 보여줄 안내(서버가 거절한 이유, 다시 확인). */
  notice: React.ReactNode;
  onSubmit: () => void;
  onCancel: () => void;
};

/** 지원할 파트와 메시지 입력. 파트가 하나뿐이면 고르는 칸 없이 바로 메시지를 쓴다. */
export function ApplyForm({ parts, options, instrument, onChoose, message, onChange, submitting, blocked, notice, onSubmit, onCancel }: ApplyFormProps) {
  const [partMissing, setPartMissing] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const inputRef = useRef<HTMLTextAreaElement | null>(null);
  const formRef = useRef<HTMLFormElement | null>(null);
  const id = useId();
  const partError = partMissing && instrument === null;

  useEffect(() => {
    // 입력칸이 조금이라도 보이면 브라우저는 스크롤하지 않아 하단 탭에 가린다. 보내기 버튼까지 보이게 직접 옮긴다.
    const firstPart = formRef.current?.querySelector<HTMLInputElement>(OPEN_PART);
    (firstPart ?? inputRef.current)?.focus({ preventScroll: true });
    formRef.current?.scrollIntoView?.({ block: 'nearest' });
  }, []);

  function submit(event: React.FormEvent) {
    event.preventDefault();
    if (submitting || blocked) return;
    if (instrument === null) {
      setPartMissing(true);
      formRef.current?.querySelector<HTMLInputElement>(OPEN_PART)?.focus();
      return;
    }
    if (!message.trim()) {
      setError('지원 메시지를 입력해 주세요.');
      inputRef.current?.focus();
      return;
    }
    setError(null);
    onSubmit();
  }

  return (
    <form ref={formRef} onSubmit={submit} noValidate>
      {parts.length > 0 && (
        <fieldset disabled={submitting} aria-describedby={partError ? `${id}-part-error` : undefined} className="mb-5">
          <legend className="mb-2 font-semibold">지원할 파트</legend>
          <div className="divide-y divide-line border-y border-line">
            {parts.map((part) => (
              <label key={part.instrument} className={`flex min-h-12 items-center gap-3 py-2 ${part.full ? 'text-ink-faint' : 'cursor-pointer'}`}>
                <input
                  type="radio"
                  name={`${id}-part`}
                  value={part.instrument}
                  checked={instrument === part.instrument}
                  disabled={part.full}
                  onChange={() => onChoose(part.instrument)}
                  className="size-5 shrink-0 accent-ink"
                />
                <span className="min-w-0 flex-1">{labelOf(part.instrument, options)}</span>
                <span className="shrink-0 text-sm tabular-nums text-ink-muted">{partProgress(part)}</span>
              </label>
            ))}
          </div>
          {partError && <p id={`${id}-part-error`} role="alert" className="mt-1 text-sm text-danger">지원할 파트를 골라 주세요.</p>}
        </fieldset>
      )}
      <label htmlFor={id} className="font-semibold">지원 메시지</label>
      <p id={`${id}-hint`} className="mt-1 text-sm text-ink-muted">연주 경력, 가능한 일정, 연주 영상 주소 등을 적어 주세요.</p>
      <textarea
        ref={inputRef}
        id={id}
        value={message}
        maxLength={MAX_LENGTH}
        // 보내는 동안 고친 글은 전송되지 않고 사라지므로 잠근다.
        readOnly={submitting}
        onChange={(event) => onChange(event.target.value)}
        aria-describedby={`${id}-hint${error ? ` ${id}-error` : ''}`}
        aria-invalid={error !== null}
        className="mt-2 h-36 w-full rounded-lg border border-line bg-surface px-3 py-2 text-base"
      />
      <div className="flex justify-between gap-3 text-[13px]">
        <p id={`${id}-error`} role="alert" className="text-danger">{error}</p>
        <p className="tabular-nums text-ink-faint">{message.length}/{MAX_LENGTH}</p>
      </div>
      {notice}
      <div className="mt-2 flex gap-2">
        <Button type="submit" loading={submitting} disabled={blocked} className="min-h-11 flex-1">{submitting ? '보내는 중' : '지원 보내기'}</Button>
        <Button type="button" variant="secondary" onClick={onCancel} disabled={submitting} className="min-h-11 px-5">취소</Button>
      </div>
    </form>
  );
}
