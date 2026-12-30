'use client';

import { useCallback, useState } from 'react';
import { InvitationRow } from '@/components/chat/InvitationRow';
import { RoomListItem } from '@/components/chat/RoomListItem';
import { PageContainer } from '@/components/layout/PageContainer';
import { BackLink } from '@/components/ui/BackLink';
import { EmptyState } from '@/components/ui/EmptyState';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { ListTail } from '@/components/ui/ListTail';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { getBff, postBff } from '@/lib/api';
import { loginHref } from '@/lib/auth/loginHref';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import type { ChatInvitation, RoomSummary } from '@/lib/chat/types';
import { failureMessage } from '@/lib/failureMessage';
import type { CursorPage } from '@/lib/feed/types';
import { useInfiniteList } from '@/lib/feed/useInfiniteList';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import { useReloadFromHere } from '@/lib/navigation/useReloadFromHere';
import { useNow } from '@/lib/useNow';

type Page<T, C> = CursorPage<T, C> | null;

/** 받은 단체방 초대와 메시지 요청. 초대는 이 자리에서 답하고, 메시지 요청은 방을 열어 읽고 답한다. */
function Inbox({ account }: { account: number }) {
  const now = useNow();
  const moveTo = useMoveFromHere();
  const reload = useReloadFromHere();
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ text: string; failed: boolean } | null>(null);

  const read = useCallback(async <T, C>(path: string, cursor: C | null): Promise<Page<T, C>> => {
    const search = cursor === null ? '' : `?cursor=${encodeURIComponent(String(cursor))}`;
    const r = await getBff<CursorPage<T, C>>(path + search, account);
    if (r.status === 401) moveTo(loginHref());
    if (r.status === 409) reload(); // 다른 계정으로 바뀌었다
    return r.ok && r.data ? r.data : null;
  }, [account, moveTo, reload]);
  const readInvitations = useCallback((cursor: number | null) => read<ChatInvitation, number>('/api/bff/chat/invitations', cursor), [read]);
  const readRequests = useCallback((cursor: string | null) => read<RoomSummary, string>('/api/bff/chat/requests', cursor), [read]);
  const invitations = useInfiniteList<ChatInvitation>(readInvitations);
  const requests = useInfiniteList<RoomSummary, string>(readRequests);

  async function answer(invitation: ChatInvitation, accepted: boolean) {
    if (busy) return;
    setBusy(true);
    setMessage(null);
    const r = await postBff(`/api/bff/chat/rooms/${invitation.roomId}/invitations/${invitation.id}/${accepted ? 'accept' : 'decline'}`, undefined, account);
    if (r.status === 409) { reload(); return; }
    if (r.ok && accepted) { moveTo(`/chat/${invitation.roomId}`); return; }
    setBusy(false);
    // 422는 그사이 거두었거나 이미 답한 초대다. 남겨 두면 눌러도 늘 실패한다. 다른 사람이 새로 보낸 초대는 다시 열면 보인다.
    if (r.ok || r.status === 422) invitations.setItems((prev) => prev.filter((item) => item.id !== invitation.id));
    setMessage(r.ok ? { text: '초대를 거절했습니다. 상대에게 알리지 않습니다.', failed: false }
      : { text: failureMessage(r, '답하지 못했습니다. 다시 시도해 주세요.'), failed: true });
  }

  if (!invitations.loaded || !requests.loaded) {
    const retry = () => { if (invitations.error) invitations.retry(); if (requests.error) requests.retry(); };
    return invitations.error || requests.error ? <LoadFailed onRetry={retry} /> : <ListSkeleton rows={3} />;
  }
  const hasInvitations = invitations.items.length > 0 || invitations.hasMore;
  const hasRequests = requests.items.length > 0 || requests.hasMore;
  return (
    <>
      <p role={message?.failed ? 'alert' : 'status'} className={`text-sm ${message?.failed ? 'text-danger' : 'text-ink-muted'}`}>{message && <span className="mb-3 block">{message.text}</span>}</p>
      {!hasInvitations && !hasRequests && <EmptyState title="받은 요청이 없습니다" />}
      {hasInvitations && (
        <section aria-labelledby="invitations-heading" className="mb-8">
          <h2 id="invitations-heading" className="mb-2 font-semibold">단체방 초대</h2>
          <ul className="border-b border-line">
            {invitations.items.map((invitation) => (
              <InvitationRow key={invitation.id} invitation={invitation} now={now} busy={busy}
                onAccept={() => void answer(invitation, true)} onDecline={() => void answer(invitation, false)} />
            ))}
          </ul>
          <ListTail {...invitations} />
        </section>
      )}
      {hasRequests && (
        <section aria-labelledby="requests-heading">
          <h2 id="requests-heading" className="mb-1 font-semibold">1:1 메시지</h2>
          <ul>{requests.items.map((room) => <RoomListItem key={room.id} room={room} myId={account} now={now} />)}</ul>
          <ListTail {...requests} />
        </section>
      )}
    </>
  );
}

export default function ChatRequestsPage() {
  const { me, failed } = useRequireMe();
  return (
    <PageContainer width="narrow" className="pb-8 pt-2 md:pt-6">
      <BackLink href="/chat">채팅</BackLink>
      <h1 className="mb-1 mt-1 text-2xl font-bold tracking-tight">메시지 요청</h1>
      <p className="mb-4 text-sm text-ink-muted">처음 연락한 회원의 메시지와 초대입니다. 수락하면 대화 목록으로 옮겨집니다.</p>
      {failed ? <LoadFailed /> : me ? <Inbox key={me.id} account={me.id} /> : <ListSkeleton rows={3} />}
    </PageContainer>
  );
}
