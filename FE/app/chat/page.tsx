'use client';

import { useRef, useState, type ReactNode } from 'react';
import Link from 'next/link';
import { RequestsLink } from '@/components/chat/RequestsLink';
import { RoomListItem } from '@/components/chat/RoomListItem';
import { PageContainer } from '@/components/layout/PageContainer';
import { EmptyState } from '@/components/ui/EmptyState';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { ListTail } from '@/components/ui/ListTail';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import { useRoomList } from '@/lib/chat/useRoomList';
import type { Me } from '@/lib/feed/types';
import { useNow } from '@/lib/useNow';

function TitleRow({ children }: { children?: ReactNode }) {
  return (
    <div className="mb-2 flex min-h-11 items-center gap-3">
      <h1 className="mr-auto text-2xl font-bold tracking-tight">채팅</h1>
      {children}
      <Link href="/chat/new" className="inline-flex min-h-11 items-center rounded-lg bg-ink px-4 text-sm font-semibold text-paper">새 대화</Link>
    </div>
  );
}

function Rooms({ me }: { me: Me }) {
  const now = useNow();
  const { items, isLoading, error, loaded, hasMore, sentinelRef, retry, refresh, hasNews, showNews } = useRoomList(me.id);
  const [refreshing, setRefreshing] = useState(false);
  const [refreshFailed, setRefreshFailed] = useState(false);
  const listRef = useRef<HTMLUListElement | null>(null);

  async function refreshNow() {
    if (refreshing) return;
    setRefreshing(true);
    setRefreshFailed(!(await refresh(true)));
    setRefreshing(false);
  }

  if (!loaded) {
    return (
      <>
        <TitleRow />
        {error
          ? <LoadFailed message="대화 목록을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요." onRetry={retry} />
          : <ListSkeleton />}
      </>
    );
  }
  return (
    <>
      <TitleRow>
        <button type="button" aria-disabled={refreshing} onClick={refreshNow} className="min-h-11 px-1 text-sm text-ink-muted">
          {refreshing ? '새로고침 중…' : '새로고침'}
        </button>
      </TitleRow>
      {refreshFailed && <p role="alert" className="mb-2 text-sm text-danger">새로고침하지 못했습니다. 잠시 후 다시 시도해 주세요.</p>}
      {/* 단추가 사라지면 초점도 사라지므로 목록으로 옮긴다. */}
      <div role="status" className="pointer-events-none sticky top-3 z-10 flex h-0 justify-center">
        {hasNews && (
          <button type="button" onClick={() => { listRef.current?.focus({ preventScroll: true }); showNews(); }}
            className="pointer-events-auto h-11 rounded-full bg-brand px-4 text-sm font-semibold text-on-brand shadow-md">
            새 대화 보기
          </button>
        )}
      </div>
      <RequestsLink account={me.id} />
      {items.length === 0
        ? <EmptyState title="아직 대화가 없습니다" description="함께 연주할 사람에게 먼저 말을 걸어 보세요." />
        : (
          <ul ref={listRef} tabIndex={-1} aria-label="대화 목록" className="outline-none">
            {items.map((room) => <RoomListItem key={room.id} room={room} myId={me.id} now={now} />)}
          </ul>
        )}
      <ListTail isLoading={isLoading} error={error} hasMore={hasMore} sentinelRef={sentinelRef} retry={retry} />
    </>
  );
}

export default function ChatListPage() {
  const { me, failed: identityFailed } = useRequireMe();

  return (
    <PageContainer width="narrow" className="pb-8 pt-2 md:pt-6">
      {me && !identityFailed ? <Rooms key={me.id} me={me} /> : (
        <>
          <TitleRow />
          {identityFailed ? <LoadFailed /> : <ListSkeleton />}
        </>
      )}
    </PageContainer>
  );
}
