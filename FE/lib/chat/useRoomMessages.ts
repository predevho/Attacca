'use client';

import { useEffect, useRef, useState, type RefObject } from 'react';
import { useRouter } from 'next/navigation';
import { loginHref } from '@/lib/auth/loginHref';
import { getBff } from '@/lib/api';
import { createCatchUp } from '@/lib/chat/catchUp';
import { mergeMessages, prependOlder, shouldStickToBottom } from '@/lib/chat/logic';
import { outboxFor, type Outbox, type OutgoingMessage } from '@/lib/chat/outbox';
import { createChatSocket } from '@/lib/chat/stompClient';
import type { ChatMessage, MessagePage, RoomDetail, RoomPhase } from '@/lib/chat/types';

/** 짧은 끊김은 알리지 않는다. */
const OFFLINE_NOTICE_MS = 2000;
/** 연결 직후의 조회와 구독 시작 사이에 온 메시지를 한 번 더 확인한다. */
const AFTER_CONNECT_MS = 1000;
/** 배포 중에는 다른 서버로 보낸 메시지가 실시간으로 오지 않을 수 있어 주기적으로 확인한다. */
const CHECK_EVERY_MS = 20_000;
const CHECK_SPREAD_MS = 10_000;

/** missing=없거나 들어갈 수 없는 방, accountChanged=다른 탭에서 다른 회원으로 로그인함. */
export type RoomProblem = 'missing' | 'accountChanged' | 'failed';

/**
 * 대화창의 메시지. 지난 대화, 실시간 수신, 놓친 메시지 채우기, 보내기를 한 목록으로 합친다.
 * `memberId`를 알기 전에는 아무것도 요청하지 않는다.
 */
export function useRoomMessages(roomId: number, memberId: number | null, scrollRef: RefObject<HTMLDivElement | null>) {
  const router = useRouter();
  const [room, setRoom] = useState<RoomDetail | null>(null);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [outgoing, setOutgoing] = useState<OutgoingMessage[]>([]);
  /** 여기까지는 빠짐없이 받았다. 읽음은 이 번호로만 보낸다. */
  const [confirmedId, setConfirmedId] = useState<number | null>(null);
  const [problem, setProblem] = useState<RoomProblem | null>(null);
  const [offline, setOffline] = useState(false);
  // 더 불러올 과거가 있으면 커서, 없으면 null. BE 이력은 최신→과거라 이 값이 "위쪽" 커서다.
  const [olderCursor, setOlderCursor] = useState<number | null>(null);
  const [loadingOlder, setLoadingOlder] = useState(false);
  // 다음 렌더에서 바닥으로 내릴지. 목록이 바뀌기 직전의 스크롤 위치로 판단해 둔다.
  const stickRef = useRef(true);
  // 이 화면이 쓰는 대기열. 화면이 끝나면 비운다. 늦은 답이 대기열을 새로 찾으면 그사이 로그인한 회원의 것을 지운다.
  const outboxRef = useRef<Outbox | null>(null);
  const refreshRef = useRef<() => Promise<boolean>>(async () => false);

  useEffect(() => {
    if (memberId === null) return;
    const account = memberId;
    const outbox = outboxFor(account, roomId);
    outboxRef.current = outbox;
    const socket = createChatSocket(account);
    let catchUp: ReturnType<typeof createCatchUp> | null = null;
    let cancelled = false;
    let phase: RoomPhase | null = null;
    let roomReads = 0;
    let offlineTimer: ReturnType<typeof setTimeout> | undefined;
    let connectTimer: ReturnType<typeof setTimeout> | undefined;
    let checkTimer: ReturnType<typeof setTimeout> | undefined;

    /** 붙이기 전에 지금 위치를 봐 둔다. 붙인 뒤에는 이미 늘어난 높이라 판단할 수 없다. */
    function rememberPosition() {
      const el = scrollRef.current;
      stickRef.current = el == null || shouldStickToBottom(el);
    }

    function showRoom(next: RoomDetail) {
      phase = next.phase;
      setRoom(next);
    }

    /** 수락이나 차단으로 방의 상태가 달라졌을 때 다시 읽는다. 겹치면 마지막에 시작한 것만 쓴다. 읽지 못했으면 false. */
    async function refreshRoom(): Promise<boolean> {
      const read = ++roomReads;
      const r = await getBff<RoomDetail>(`/api/bff/chat/rooms/${roomId}`, account);
      if (!cancelled && read === roomReads && r.ok && r.data) showRoom(r.data);
      return r.ok;
    }
    refreshRef.current = refreshRoom;

    /** 요청을 보내거나 기다리는 동안에는 메시지가 오가면 방의 상태도 바뀐다. */
    function refreshIfUnsettled() {
      if (phase !== null && phase !== 'OPEN') void refreshRoom();
    }

    function add(incoming: ChatMessage[]) {
      rememberPosition();
      setMessages((cur) => mergeMessages(cur, incoming));
      outbox.confirm(incoming);
    }

    /** 화면을 떠날 때와 더 진행할 수 없을 때 모두 여기로 끝낸다. 그 뒤에 온 답은 아무것도 다시 켜지 못한다. */
    function end() {
      cancelled = true;
      if (outboxRef.current === outbox) outboxRef.current = null;
      refreshRef.current = async () => false;
      stopListening();
      catchUp?.close();
      socket.disconnect();
      [offlineTimer, connectTimer, checkTimer].forEach(clearTimeout);
      document.removeEventListener('visibilitychange', checkIfVisible);
      window.removeEventListener('online', checkIfVisible);
    }

    function stop(status?: number) {
      if (cancelled) return;
      end();
      // 방이나 로그인의 문제면 남은 메시지도 보낼 수 없다. 서버 오류로 못 불러온 것이면 보내기는 계속한다.
      if (status !== undefined && status >= 400 && status < 500) outbox.halt();
      if (status === 401) router.push(loginHref());
      else if (status === 409) setProblem('accountChanged');
      else if (status === 403 || status === 404) setProblem('missing');
      else setProblem('failed');
    }

    const stopListening = outbox.listen({
      onChange: (entries) => { rememberPosition(); setOutgoing(entries); },
      onSaved: (message) => { add([message]); catchUp?.sawMessage(message.id); refreshIfUnsettled(); },
      onStopped: stop,
      onRefused: () => void refreshRoom(),
    });

    async function init() {
      const [detail, history] = await Promise.all([
        getBff<RoomDetail>(`/api/bff/chat/rooms/${roomId}`, account),
        getBff<MessagePage>(`/api/bff/chat/rooms/${roomId}/messages`, account),
      ]);
      if (cancelled) return;
      // 지난 대화 없이 새 메시지를 받으면, 보지 못한 과거까지 읽음으로 처리된다. 그래서 여기서 멈춘다.
      if (!detail.ok || !history.ok) { stop(detail.ok ? history.status : detail.status); return; }
      const page = history.data as MessagePage;
      const newest = page.items[0]?.id ?? 0;
      showRoom(detail.data as RoomDetail);
      add(page.items);
      setConfirmedId(newest);
      setOlderCursor(page.nextCursor);
      stickRef.current = true; // 처음 열면 최신 대화가 보여야 한다

      const filler = createCatchUp({
        roomId, memberId: account, from: newest,
        onPage: (items, upTo) => { add(items); setConfirmedId(upTo); if (items.length > 0) refreshIfUnsettled(); },
        onStopped: stop,
      });
      catchUp = filler;
      socket.connect({
        onConnect: () => {
          clearTimeout(offlineTimer);
          offlineTimer = undefined;
          setOffline(false);
          void filler.run();
          clearTimeout(connectTimer);
          connectTimer = setTimeout(() => void filler.run(), AFTER_CONNECT_MS);
        },
        onError: () => { offlineTimer ??= setTimeout(() => setOffline(true), OFFLINE_NOTICE_MS); },
        onStopped: stop,
      });
      socket.subscribeRoom(roomId, (message) => { add([message]); filler.sawMessage(message.id); refreshIfUnsettled(); });
      checkLater();
    }

    function checkIfVisible() {
      if (document.visibilityState !== 'visible') return;
      void catchUp?.run();
      refreshIfUnsettled(); // 상대가 수락한 것은 따로 알려 주지 않는다
    }

    function checkLater() {
      checkTimer = setTimeout(() => { checkIfVisible(); checkLater(); }, CHECK_EVERY_MS + Math.random() * CHECK_SPREAD_MS);
    }

    void init();
    document.addEventListener('visibilitychange', checkIfVisible);
    window.addEventListener('online', checkIfVisible);
    return end;
    // router는 테스트에서 매번 새 참조일 수 있어 의존성에서 제외한다. 넣으면 소켓을 다시 연결한다.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [roomId, memberId]);

  // 바닥 고정. 이전 대화를 읽는 중이면 stickRef가 false라 건드리지 않는다.
  useEffect(() => {
    const el = scrollRef.current;
    if (stickRef.current && el) el.scrollTop = el.scrollHeight;
  }, [messages, outgoing, scrollRef]);

  // 창이나 키보드 때문에 대화창이 줄어도, 바닥을 보고 있었으면 바닥을 유지한다.
  useEffect(() => {
    const el = scrollRef.current;
    if (!el) return;
    let atBottom = true;
    const onScroll = () => { atBottom = shouldStickToBottom(el); };
    const observer = new ResizeObserver(() => { if (atBottom) el.scrollTop = el.scrollHeight; });
    el.addEventListener('scroll', onScroll);
    observer.observe(el);
    return () => { el.removeEventListener('scroll', onScroll); observer.disconnect(); };
  }, [scrollRef]);

  async function loadOlder() {
    const outbox = outboxRef.current;
    if (olderCursor == null || loadingOlder || memberId === null || !outbox) return;
    setLoadingOlder(true);
    const r = await getBff<MessagePage>(`/api/bff/chat/rooms/${roomId}/messages?cursor=${olderCursor}`, memberId);
    if (outboxRef.current !== outbox) return;
    if (r.ok) {
      const page = r.data as MessagePage;
      // 기다리는 동안 스크롤하거나 새 글이 왔을 수 있어, 붙이기 직전의 위치를 쓴다.
      const el = scrollRef.current;
      const before = el ? el.scrollHeight - el.scrollTop : 0;
      stickRef.current = false; // 과거를 붙이는 중이다 — 바닥으로 끌어내리면 안 된다
      setMessages((cur) => prependOlder(cur, page.items));
      outbox.confirm(page.items);
      stickRef.current = false; // confirm의 알림이 지금 위치로 다시 정했을 수 있다
      setOlderCursor(page.nextCursor);
      // 위로 내용이 늘어난 만큼 보정하지 않으면 읽던 자리가 아래로 밀려난다.
      requestAnimationFrame(() => {
        const now = scrollRef.current;
        if (now) now.scrollTop = now.scrollHeight - before;
      });
    }
    setLoadingOlder(false);
  }

  return {
    room, setRoom, refreshRoom: () => refreshRef.current(), messages, outgoing, confirmedId, problem, offline, olderCursor, loadingOlder, loadOlder,
    // 직접 보낸 것은 과거를 읽던 중이어도 바닥으로 따라간다.
    send: (content: string) => { outboxRef.current?.send(content); stickRef.current = true; },
    retry: (id: string) => { outboxRef.current?.retry(id); stickRef.current = true; },
    discard: (id: string) => outboxRef.current?.discard(id),
  };
}
