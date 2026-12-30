'use client';

import { useId, useState } from 'react';
import { AttachmentPicker } from '@/components/files/AttachmentPicker';
import { PageContainer } from '@/components/layout/PageContainer';
import { BackLink } from '@/components/ui/BackLink';
import { Button } from '@/components/ui/Button';
import { LengthHint } from '@/components/ui/LengthHint';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { postBff } from '@/lib/api';
import { useTemporaryAttachments } from '@/lib/attachments/useTemporaryAttachments';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import { POST_MAX_LENGTH } from '@/lib/feed/logic';
import type { Post } from '@/lib/feed/types';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';

/** 글쓰기. 파일을 먼저 올리고 글을 보낸다. 실패해도 쓴 글과 이미 올린 파일은 그대로 두고, 성공하면 떠날 때까지 잠가 둔다. */
function PostForm({ account }: { account: number }) {
  const id = useId();
  const moveTo = useMoveFromHere();
  const attachments = useTemporaryAttachments(account);
  const [content, setContent] = useState('');
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const busy = sending || attachments.uploading;

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    if (busy || !content.trim()) return;
    setSending(true);
    setError(null);
    const upload = await attachments.upload();
    if (!upload.ok) { setSending(false); return; } // 어떤 파일이 실패했는지는 파일 목록이 알린다
    const r = await postBff<Post>('/api/bff/feed/posts', { content: content.trim(), attachmentIds: upload.attachmentIds }, account);
    if (r.ok && r.data) { moveTo(`/feed/${r.data.id}`, 'replace'); return; }
    setSending(false);
    setError(r.message ?? '글을 올리지 못했습니다. 다시 시도해 주세요.');
  }

  return (
    <form onSubmit={submit} className="mt-3">
      <fieldset disabled={busy} className="min-w-0">
        <textarea autoFocus value={content} maxLength={POST_MAX_LENGTH} placeholder="오늘 연습은 어땠나요?" aria-label="게시글 내용"
          aria-invalid={error ? true : undefined} aria-describedby={error ? `${id}-count ${id}-error` : `${id}-count`}
          onChange={(event) => setContent(event.target.value)}
          className="field-sizing-content min-h-48 w-full resize-none rounded-lg border border-line bg-surface px-3 py-2.5 text-[17px] leading-relaxed" />
        <div className="mb-3 text-right"><LengthHint id={`${id}-count`} length={content.length} max={POST_MAX_LENGTH} /></div>
        <AttachmentPicker items={attachments.items} error={attachments.error} disabled={busy}
          onAdd={attachments.addFiles} onRemove={attachments.remove} onRetry={attachments.retry} />
      </fieldset>
      {error && <p id={`${id}-error`} role="alert" className="mt-4 text-sm text-danger">{error}</p>}
      <Button type="submit" disabled={!content.trim()} loading={busy} className="mt-6 min-h-12 w-full text-base">{busy ? '올리는 중' : '올리기'}</Button>
    </form>
  );
}

export default function FeedNewPage() {
  const { me, failed: identityFailed } = useRequireMe();

  return (
    <PageContainer width="narrow" className="pb-8 pt-2 md:pt-6">
      <BackLink href="/feed">피드</BackLink>
      <h1 className="mt-1 text-2xl font-bold tracking-tight">글쓰기</h1>
      {identityFailed ? <div className="mt-4"><LoadFailed /></div>
        : me ? <PostForm account={me.id} />
          : <p role="status" className="py-10 text-center text-sm text-ink-faint">불러오는 중…</p>}
    </PageContainer>
  );
}
