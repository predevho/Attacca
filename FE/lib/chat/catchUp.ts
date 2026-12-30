import { getBff } from '@/lib/api';
import type { ChatMessage, MessagePage } from '@/lib/chat/types';

const PAGE_SIZE = 50;
const FIRST_RETRY_MS = 1000;
const MAX_RETRY_MS = 30_000;
/** 실시간으로 잇달아 온 메시지를 한 번에 확인하려고 잠깐 모은다. */
const GATHER_MS = 300;
/** 답이 없는 조회 하나가 다음 확인까지 막지 않게 한다. */
const REQUEST_TIMEOUT_MS = 10_000;
const STOP_STATUSES = [401, 403, 404, 409];

export type CatchUpOptions = {
  roomId: number;
  memberId: number;
  /** 이 번호까지는 빠짐없이 받았다. 빈 방이면 0. */
  from: number;
  /** `upTo`까지 빠짐없이 받았다. */
  onPage: (messages: ChatMessage[], upTo: number) => void;
  /** 다시 해도 소용없는 답을 받아 멈췄다. */
  onStopped: (status: number) => void;
};

/**
 * 놓친 메시지를 채운다. 실시간 수신은 연결이 끊기거나 서버가 바뀌는 동안의 메시지를 빠뜨릴 수 있다.
 *
 * 기준 번호는 여기서 이어 읽은 곳까지만 올린다. 실시간으로 온 번호로 올리면 그 앞에 빠진 메시지를 건너뛴다.
 */
export function createCatchUp({ roomId, memberId, from, onPage, onStopped }: CatchUpOptions) {
  let upTo = from;
  let running = false;
  let again = false;
  let closed = false;
  let retryDelay = FIRST_RETRY_MS;
  let timer: ReturnType<typeof setTimeout> | undefined;
  let inFlight: AbortController | null = null;

  function later(ms: number) {
    clearTimeout(timer);
    timer = setTimeout(() => void run(), ms);
  }

  async function fetchNext() {
    const controller = new AbortController();
    inFlight = controller;
    const timeout = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
    const result = await getBff<MessagePage>(
      `/api/bff/chat/rooms/${roomId}/messages?after=${upTo}&size=${PAGE_SIZE}`, memberId, controller.signal);
    clearTimeout(timeout);
    return result;
  }

  /** 지금 채운다. 채우는 중에 또 부르면 끝난 뒤 한 번 더 한다. */
  async function run() {
    if (closed) return;
    if (running) { again = true; return; }
    clearTimeout(timer);
    running = true;
    let more = true;
    while (more) {
      again = false;
      const r = await fetchNext();
      if (closed) return;
      if (!r.ok) {
        running = false;
        if (r.status !== undefined && STOP_STATUSES.includes(r.status)) { close(); onStopped(r.status); return; }
        // 안 보는 탭은 되풀이하지 않는다. 돌아오면 다시 부른다.
        if (document.visibilityState === 'visible') later(retryDelay);
        retryDelay = Math.min(retryDelay * 2, MAX_RETRY_MS);
        return;
      }
      retryDelay = FIRST_RETRY_MS;
      const { items, nextCursor } = r.data as MessagePage;
      if (items.length > 0) {
        upTo = items[items.length - 1].id;
        onPage(items, upTo);
      }
      more = nextCursor != null || again;
    }
    running = false;
  }

  /** 아직 확인하지 않은 메시지가 실시간으로 왔을 때. 그 앞에 빠진 것이 없는지 곧 확인한다. */
  function sawMessage(id: number) {
    if (closed || id <= upTo) return;
    if (running) again = true;
    else later(GATHER_MS);
  }

  function close() {
    closed = true;
    clearTimeout(timer);
    inFlight?.abort();
  }

  return { run, sawMessage, close };
}
