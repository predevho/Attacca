'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { NotificationRow } from '@/components/notification/NotificationRow';
import { Button } from '@/components/ui/Button';
import { EmptyState } from '@/components/ui/EmptyState';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { ListTail } from '@/components/ui/ListTail';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { getBff, peekBff, postBff } from '@/lib/api';
import { loginHref } from '@/lib/auth/loginHref';
import { failureMessage } from '@/lib/failureMessage';
import type { CursorPage } from '@/lib/feed/types';
import { useInfiniteList } from '@/lib/feed/useInfiniteList';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import type { Notification } from '@/lib/notification/types';
import { refreshUnread, useUnread } from '@/lib/notification/unread';
import { useNow } from '@/lib/useNow';

type Page = CursorPage<Notification, string>;

/** 새로 읽은 첫 쪽을 합친다. 새 알림은 맨 위에 붙이고, 다른 탭에서 읽은 것은 읽음으로 바꾼다. 아래쪽은 그대로 둔다. */
function mergeFirstPage(prev: Notification[], first: Notification[]): Notification[] {
  const read = new Set(first.filter((n) => n.read).map((n) => n.id));
  const known = new Set(prev.map((n) => n.id));
  return [...first.filter((n) => !known.has(n.id)), ...prev.map((n) => (!n.read && read.has(n.id) ? { ...n, read: true } : n))];
}

/** 누구의 알림인지 확인된 뒤에 그린다. */
export function NotificationList({ account }: { account: number }) {
  const moveTo = useMoveFromHere();
  const now = useNow();
  const unread = useUnread(account);
  const [readingAll, setReadingAll] = useState(false);
  const [message, setMessage] = useState<string | null>(null);

  // 이 화면에서 읽은 것. 읽기 전에 보낸 목록 요청이 늦게 와도 읽지 않은 것으로 되돌리지 않는다.
  const readRef = useRef({ upToId: 0, ids: new Set<number>() });
  const withReads = useCallback((page: Page): Page => {
    const { upToId, ids } = readRef.current;
    return { ...page, items: page.items.map((n) => (!n.read && (n.id <= upToId || ids.has(n.id)) ? { ...n, read: true } : n)) };
  }, []);

  const fetchPage = useCallback(async (cursor: string | null) => {
    const r = await getBff<Page>(`/api/bff/notifications${cursor === null ? '' : `?cursor=${cursor}`}`, account);
    if (r.status === 401) moveTo(loginHref());
    return r.ok && r.data ? withReads(r.data) : null;
  }, [moveTo, account, withReads]);
  const list = useInfiniteList<Notification, string>(fetchPage);
  const { items, setItems, reset, loaded } = list;
  const itemsRef = useRef(items);
  useEffect(() => { itemsRef.current = items; }, [items]);

  // 종이 수를 확인할 때마다 첫 쪽도 다시 읽는다. 수만 비교하면 다른 탭에서 하나 읽고 하나가 새로 온 것을 놓친다.
  const checks = unread?.checks;
  const latestRef = useRef(0);
  useEffect(() => {
    if (!loaded || checks === undefined) return;
    const mine = ++latestRef.current;
    void peekBff<Page>('/api/bff/notifications', account).then((r) => {
      if (mine !== latestRef.current || !r?.ok || !r.data) return;
      const page = withReads(r.data);
      const known = new Set(itemsRef.current.map((n) => n.id));
      // 겹치는 것이 하나도 없으면 사이에 빠진 알림이 있을 수 있어 처음부터 다시 시작한다.
      if (page.items.every((n) => !known.has(n.id))) reset(page);
      else setItems((prev) => mergeFirstPage(prev, page.items));
    });
  }, [loaded, checks, account, withReads, reset, setItems]);

  function applyReads() {
    setItems((prev) => withReads({ items: prev, nextCursor: null }).items);
  }

  /** 화면 이동을 기다리게 하지 않는다. 실패하면 읽지 않은 채로 남아 다음에 다시 보인다. */
  async function open(notification: Notification) {
    if (notification.read) return;
    const r = await postBff(`/api/bff/notifications/${notification.id}/read`, undefined, account);
    if (!r.ok) return;
    readRef.current.ids.add(notification.id);
    applyReads();
    void refreshUnread(account);
  }

  async function readAll() {
    if (readingAll) return;
    const upToId = Math.max(...items.map((n) => n.id));
    setReadingAll(true);
    setMessage(null);
    const r = await postBff('/api/bff/notifications/read-all', { upToId }, account);
    setReadingAll(false);
    if (r.status === 401) { moveTo(loginHref()); return; }
    if (!r.ok) { setMessage(failureMessage(r, '읽음으로 바꾸지 못했습니다. 다시 시도해 주세요.')); return; }
    readRef.current.upToId = Math.max(readRef.current.upToId, upToId);
    applyReads();
    void refreshUnread(account);
  }

  if (!loaded) {
    return list.error
      ? <LoadFailed message="알림을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요." onRetry={list.retry} />
      : <ListSkeleton rows={4} />;
  }
  if (items.length === 0) {
    return <EmptyState title="아직 받은 알림이 없습니다" description="지원 결과와 심사 결과를 여기에서 알려 드립니다." />;
  }
  const hasUnread = (unread?.count ?? 0) > 0 || items.some((n) => !n.read);
  return (
    <>
      <div className="mb-2 flex min-h-11 items-center justify-between gap-3">
        <p className="text-sm text-ink-muted">90일이 지난 알림은 지워집니다.</p>
        <Button type="button" variant="secondary" loading={readingAll} disabled={!hasUnread} onClick={() => void readAll()} className="min-h-11 shrink-0 px-4">모두 읽음</Button>
      </div>
      {message && <p role="alert" className="mb-2 text-sm text-danger">{message}</p>}
      <ul className="border-b border-line">
        {items.map((n) => <NotificationRow key={n.id} notification={n} now={now} onOpen={(opened) => void open(opened)} />)}
      </ul>
      <ListTail {...list} />
    </>
  );
}
