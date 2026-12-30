'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { loginHref } from '@/lib/auth/loginHref';
import { getBff } from '@/lib/api';
import type { RoomSummary } from '@/lib/chat/types';
import type { CursorPage } from '@/lib/feed/types';
import { useInfiniteList } from '@/lib/feed/useInfiniteList';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import { useReloadFromHere } from '@/lib/navigation/useReloadFromHere';

const REFRESH_EVERY = 20_000;
/** 이만큼 내려왔으면 아래쪽을 읽는 중으로 본다. */
const READING_FROM = 80;

type RoomPage = CursorPage<RoomSummary, string>;

async function readRooms(cursor: string | null, account: number) {
  const search = cursor === null ? '' : `?cursor=${encodeURIComponent(cursor)}`;
  const r = await getBff<RoomPage>(`/api/bff/chat/rooms${search}`, account);
  return { page: r.ok && r.data ? r.data : null, status: r.status };
}

/** 새로 읽은 첫 쪽으로 방의 순서나 구성이 달라지는지. `hasMore`는 지금 목록 뒤에 더 읽을 쪽이 있는지다. */
export function isRearranged(items: RoomSummary[], hasMore: boolean, first: RoomPage): boolean {
  const firstHasMore = first.nextCursor !== null;
  if (items.length > first.items.length ? !firstHasMore : hasMore !== firstHasMore) return true;
  return first.items.some((room, i) => items[i]?.id !== room.id);
}

/**
 * 대화방 목록. 화면을 보고 있는 동안 첫 쪽을 다시 읽어 새 메시지를 반영한다.
 * 순서가 그대로면 내용만 바꾼다. 순서가 바뀌면 둘째 쪽부터의 경계도 달라지므로 첫 쪽부터 새로 시작한다.
 * 아래쪽을 읽는 중에는 줄을 옮기지 않고 `hasNews`로 알린다.
 */
export function useRoomList(account: number) {
  const moveTo = useMoveFromHere();
  const reload = useReloadFromHere();
  const leaveIfEnded = useCallback((status?: number) => {
    if (status === 401) moveTo(loginHref());
    if (status === 409) reload(); // 다른 계정으로 바뀌었다
  }, [moveTo, reload]);
  const fetchPage = useCallback(async (cursor: string | null) => {
    const { page, status } = await readRooms(cursor, account);
    leaveIfEnded(status);
    return page;
  }, [account, leaveIfEnded]);
  const list = useInfiniteList<RoomSummary, string>(fetchPage);
  const { items, setItems, hasMore, loaded, retry, reset } = list;
  const [news, setNews] = useState<RoomPage | null>(null);

  const shownRef = useRef({ items, hasMore });
  useEffect(() => { shownRef.current = { items, hasMore }; }, [items, hasMore]);
  const runningRef = useRef<Promise<boolean> | null>(null);
  const restartRef = useRef(false);

  const apply = useCallback((first: RoomPage, restart: boolean) => {
    const rearranged = isRearranged(shownRef.current.items, shownRef.current.hasMore, first);
    if (restart || (rearranged && window.scrollY <= READING_FROM)) {
      reset(first);
      setNews(null);
      return;
    }
    const fresh = new Map(first.items.map((room) => [room.id, room]));
    setItems((cur) => cur.map((room) => fresh.get(room.id) ?? room));
    setNews(rearranged ? first : null);
  }, [reset, setItems]);

  /**
   * 첫 쪽을 다시 읽는다. 이미 읽는 중이면 그 결과를 함께 기다린다. 실패하면 목록을 그대로 두고 false.
   * `restart`면 첫 쪽이 그대로여도 처음부터 다시 시작한다. 둘째 쪽 뒤에서 바뀐 것은 첫 쪽만 봐서는 알 수 없다.
   */
  const refresh = useCallback((restart = false): Promise<boolean> => {
    if (!loaded) { retry(); return Promise.resolve(true); }
    if (restart) restartRef.current = true;
    runningRef.current ??= readRooms(null, account).then(({ page, status }) => {
      runningRef.current = null;
      const restartNow = restartRef.current;
      restartRef.current = false;
      if (page) apply(page, restartNow);
      else leaveIfEnded(status);
      return page !== null;
    });
    return runningRef.current;
  }, [loaded, retry, apply, account, leaveIfEnded]);

  useEffect(() => {
    const refreshIfVisible = () => { if (document.visibilityState === 'visible') void refresh(); };
    const timer = setInterval(refreshIfVisible, REFRESH_EVERY);
    document.addEventListener('visibilitychange', refreshIfVisible);
    window.addEventListener('online', refreshIfVisible);
    return () => {
      clearInterval(timer);
      document.removeEventListener('visibilitychange', refreshIfVisible);
      window.removeEventListener('online', refreshIfVisible);
    };
  }, [refresh]);

  const showNews = useCallback(() => {
    if (!news) return;
    reset(news);
    setNews(null);
    window.scrollTo({ top: 0 });
  }, [news, reset]);

  return { ...list, refresh, hasNews: news !== null, showNews };
}
