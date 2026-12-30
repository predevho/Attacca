'use client';

import { useId, useState } from 'react';
import { Button } from '@/components/ui/Button';
import { LengthHint } from '@/components/ui/LengthHint';
import { POST_MAX_LENGTH } from '@/lib/feed/logic';

type PostEditorProps = {
  content: string;
  /** 저장한다. 실패하면 보여줄 말을, 성공하면 null을 돌려준다. */
  onSave: (content: string) => Promise<string | null>;
  onCancel: () => void;
};

/** 글 고치기. 실패해도 고친 내용은 그대로 둔다. */
export function PostEditor({ content, onSave, onCancel }: PostEditorProps) {
  const id = useId();
  const [draft, setDraft] = useState(content);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function save(event: React.FormEvent) {
    event.preventDefault();
    if (saving || !draft.trim()) return;
    setSaving(true);
    setError(null);
    const problem = await onSave(draft.trim());
    if (problem) { setSaving(false); setError(problem); } // 성공하면 이 칸이 사라진다
  }

  return (
    <form onSubmit={save} className="mt-3">
      <textarea autoFocus value={draft} maxLength={POST_MAX_LENGTH} readOnly={saving} aria-label="게시글 내용"
        aria-invalid={error ? true : undefined} aria-describedby={error ? `${id}-count ${id}-error` : `${id}-count`}
        onFocus={(event) => event.target.setSelectionRange(content.length, content.length)}
        onChange={(event) => setDraft(event.target.value)}
        className="field-sizing-content min-h-40 w-full resize-y rounded-lg border border-line bg-surface px-3 py-2.5 leading-relaxed" />
      {error && <p id={`${id}-error`} role="alert" className="text-sm text-danger">{error}</p>}
      <div className="mt-2 flex items-center justify-between gap-3">
        <LengthHint id={`${id}-count`} length={draft.length} max={POST_MAX_LENGTH} />
        <div className="flex gap-2">
          <Button variant="secondary" type="button" onClick={onCancel} disabled={saving} className="min-h-11 px-4">취소</Button>
          <Button type="submit" disabled={!draft.trim()} loading={saving} className="min-h-11 px-4">{saving ? '저장 중' : '저장'}</Button>
        </div>
      </div>
    </form>
  );
}
