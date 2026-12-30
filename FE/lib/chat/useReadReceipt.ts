'use client';

import { useEffect, useRef, type RefObject } from 'react';
import { postBff } from '@/lib/api';

const FIRST_RETRY_MS = 5000;
const MAX_RETRY_MS = 60_000;

/**
 * 마지막 메시지를 화면에서 실제로 봤을 때만 읽음으로 보낸다.
 *
 * "봤다"의 조건은 두 가지다. 브라우저 탭이 보이는 상태이고, 대화의 끝(`endRef`)이 화면 안에 있어야 한다.
 * 스크롤 값만으로는 부족하다. 모바일 메뉴가 펼쳐져 대화창이 화면 아래로 밀려도 안쪽 스크롤은 바닥이기 때문이다.
 * IntersectionObserver는 스크롤, 창 크기 변경, 메뉴 펼침을 모두 반영한다.
 *
 * `lastId`는 빠짐없이 받은 마지막 메시지다. 실시간으로 먼저 온 번호를 보내면 그 앞에 빠진 메시지까지 읽음이 된다.
 *
 * 메시지가 도착한 순간에 조건이 안 맞았거나 전송이 실패했으면, 끝이 보이거나 탭으로 돌아오거나
 * 인터넷이 다시 연결될 때 다시 확인한다.
 */
export function useReadReceipt(
  roomId: number,
  memberId: number | null,
  lastId: number | null,
  endRef: RefObject<HTMLDivElement | null>,
) {
  // 마지막으로 보낸 메시지 id. 같은 요청을 반복하지 않게 한다.
  const sentRef = useRef<number | null>(null);

  useEffect(() => {
    const end = endRef.current;
    if (memberId === null || !lastId || !end) return;
    const account = memberId;
    // 메시지가 바뀌면 관찰도 새로 시작한다. 이전 메시지 때의 "보임"을 새 메시지에 쓰지 않기 위해서다.
    let endVisible = false;
    let ended = false;
    let retryDelay = FIRST_RETRY_MS;
    let timer: ReturnType<typeof setTimeout> | undefined;

    async function sendIfSeen() {
      if (sentRef.current === lastId) return;
      if (!endVisible || document.visibilityState !== 'visible') return;

      sentRef.current = lastId;
      const r = await postBff(`/api/bff/chat/rooms/${roomId}/read`, { lastReadMessageId: lastId }, account);
      // 실패하면 표시를 되돌려 다음 확인 때 다시 보낸다. 그사이 더 최신 것을 보냈다면 그대로 둔다.
      if (r.ok || sentRef.current !== lastId) return;
      sentRef.current = null;
      // 서버 오류나 끊김이면 계속 보고 있는 동안 다시 보낸다. 새 메시지가 없으면 다시 확인할 계기가 없다.
      if (ended || (r.status !== undefined && r.status < 500)) return;
      clearTimeout(timer);
      timer = setTimeout(sendIfSeen, retryDelay);
      retryDelay = Math.min(retryDelay * 2, MAX_RETRY_MS);
    }

    const observer = new IntersectionObserver((entries) => {
      endVisible = entries.at(-1)?.isIntersecting ?? false;
      void sendIfSeen();
    });
    observer.observe(end);
    document.addEventListener('visibilitychange', sendIfSeen);
    window.addEventListener('online', sendIfSeen);
    return () => {
      ended = true;
      clearTimeout(timer);
      observer.disconnect();
      document.removeEventListener('visibilitychange', sendIfSeen);
      window.removeEventListener('online', sendIfSeen);
    };
  }, [roomId, memberId, lastId, endRef]);
}
