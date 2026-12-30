'use client';

import { useId, useRef, useState, type RefObject } from 'react';
import { LengthHint } from '@/components/ui/LengthHint';
import { useBottomBar } from '@/lib/useBottomBar';

const MAX_LENGTH = 500;

type CommentComposerProps = {
  inputRef: RefObject<HTMLTextAreaElement | null>;
  /** 댓글을 보낸다. 실패하면 사용자에게 보여줄 말을, 성공하면 null을 돌려준다. */
  onSubmit: (content: string) => Promise<string | null>;
};

/**
 * 댓글 입력. 글이 길어도 바로 쓸 수 있게 화면 아래에 붙는다. Enter는 줄바꿈이고 단추로만 보낸다.
 * sticky는 부모 안에서만 붙으므로 본문과 댓글을 함께 담은 곳에 바로 넣어야 한다.
 */
export function CommentComposer({ inputRef, onSubmit }: CommentComposerProps) {
  const id = useId();
  const [content, setContent] = useState('');
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const formRef = useRef<HTMLFormElement | null>(null);

  useBottomBar(formRef);

  const blocked = sending || content.trim().length === 0;

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    if (blocked) return;
    setSending(true);
    setError(null);
    const problem = await onSubmit(content.trim());
    setSending(false);
    if (problem) setError(problem);
    else setContent('');
  }

  return (
    <form ref={formRef} onSubmit={submit} aria-label="댓글 쓰기" data-bottom-bar
      className="sticky bottom-[calc(3.5rem+1px+env(safe-area-inset-bottom))] z-10 mt-4 border-t border-line bg-paper py-2 md:bottom-0">
      {error && <p id={`${id}-error`} role="alert" className="pb-2 text-sm text-danger">{error}</p>}
      <div className="flex items-end gap-2">
        <textarea
          ref={inputRef}
          rows={1}
          value={content}
          maxLength={MAX_LENGTH}
          readOnly={sending}
          placeholder="댓글을 입력하세요"
          aria-label="댓글"
          aria-invalid={error ? true : undefined}
          aria-describedby={error ? `${id}-count ${id}-error` : `${id}-count`}
          onChange={(event) => setContent(event.target.value)}
          className="field-sizing-content max-h-40 min-h-11 min-w-0 flex-1 resize-none rounded-[22px] bg-surface-muted px-4 py-2.5 leading-normal"
        />
        {/* disabled로 막으면 보내는 순간 초점을 잃으므로 aria-disabled를 쓴다. */}
        <button type="submit" aria-disabled={blocked} className={`min-h-11 shrink-0 rounded-lg px-3 text-sm font-semibold ${blocked ? 'text-ink-faint' : 'text-brand'}`}>
          {sending ? '등록 중…' : '등록'}
        </button>
      </div>
      <LengthHint id={`${id}-count`} length={content.length} max={MAX_LENGTH} />
    </form>
  );
}
