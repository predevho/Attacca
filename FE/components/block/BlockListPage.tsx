'use client';

import { useCallback, useState } from 'react';
import { AuthorBadge } from '@/components/feed/AuthorBadge';
import { PageContainer } from '@/components/layout/PageContainer';
import { Avatar } from '@/components/ui/Avatar';
import { BackLink } from '@/components/ui/BackLink';
import { Button } from '@/components/ui/Button';
import { EmptyState } from '@/components/ui/EmptyState';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { ListTail } from '@/components/ui/ListTail';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { MemberLink } from '@/components/ui/MemberLink';
import { deleteBff, getBff } from '@/lib/api';
import { loginHref } from '@/lib/auth/loginHref';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import { failureMessage } from '@/lib/failureMessage';
import type { Author, CursorPage } from '@/lib/feed/types';
import { useInfiniteList } from '@/lib/feed/useInfiniteList';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import { useReloadFromHere } from '@/lib/navigation/useReloadFromHere';

function BlockedRows({ account }: { account: number }) {
  const moveTo = useMoveFromHere();
  const reload = useReloadFromHere();
  const [unblockingId, setUnblockingId] = useState<number | null>(null);
  const [message, setMessage] = useState<{ text: string; failed: boolean } | null>(null);
  const fetchPage = useCallback(async (cursor: number | null) => {
    const r = await getBff<CursorPage<Author>>(`/api/bff/members/me/blocks${cursor === null ? '' : `?cursor=${cursor}`}`, account);
    if (r.status === 401) moveTo(loginHref());
    if (r.status === 409) reload(); // 다른 계정으로 바뀌었다
    return r.ok && r.data ? r.data : null;
  }, [account, moveTo, reload]);
  const list = useInfiniteList<Author>(fetchPage);
  const { items, setItems, hasMore } = list;

  async function unblock(member: Author) {
    if (unblockingId !== null) return;
    setUnblockingId(member.id);
    setMessage(null);
    const r = await deleteBff(`/api/bff/members/${member.id}/block`, account);
    setUnblockingId(null);
    if (r.status === 409) { reload(); return; }
    if (r.ok) setItems((prev) => prev.filter((item) => item.id !== member.id));
    setMessage(r.ok ? { text: `${member.nickname} 님의 차단을 풀었습니다.`, failed: false }
      : { text: failureMessage(r, '차단을 풀지 못했습니다. 다시 시도해 주세요.'), failed: true });
  }

  if (!list.loaded) return list.error ? <LoadFailed onRetry={list.retry} /> : <ListSkeleton rows={3} />;
  return (
    <>
      <p role={message?.failed ? 'alert' : 'status'} className={`text-sm ${message?.failed ? 'text-danger' : 'text-ink-muted'}`}>{message && <span className="mb-3 block">{message.text}</span>}</p>
      {items.length === 0 && !hasMore && <EmptyState title="차단한 회원이 없습니다" />}
      {items.length > 0 && (
        <ul className="border-b border-line">
          {items.map((member) => (
            <li key={member.id} className="flex min-h-16 items-center gap-3 border-t border-line py-2">
              <MemberLink member={member} decorative><Avatar member={member} /></MemberLink>
              <span className="min-w-0 flex-1 wrap-anywhere"><MemberLink member={member}><AuthorBadge author={member} strong /></MemberLink></span>
              <Button type="button" variant="secondary" disabled={unblockingId !== null} aria-label={`${member.nickname} 님 차단 해제`} onClick={() => void unblock(member)} className="min-h-11 shrink-0">차단 해제</Button>
            </li>
          ))}
        </ul>
      )}
      <ListTail {...list} />
    </>
  );
}

/** 내가 차단한 회원의 목록. 본인만 본다. */
export function BlockListPage() {
  const { me, failed } = useRequireMe();
  return (
    <PageContainer width="narrow" className="pb-8 pt-2 md:pt-6">
      <BackLink href="/profile/account">계정 설정</BackLink>
      <h1 className="mb-1 mt-1 text-2xl font-bold tracking-tight">차단한 회원</h1>
      <p className="mb-4 text-sm text-ink-muted">차단한 사실은 상대에게 알리지 않습니다.</p>
      {failed ? <LoadFailed /> : me ? <BlockedRows key={me.id} account={me.id} /> : <ListSkeleton rows={3} />}
    </PageContainer>
  );
}
