import { postBff, type BffResult } from '@/lib/api';
import type { ChatMessage } from '@/lib/chat/types';

/**
 * 아직 저장됐다는 답을 받지 못한 내 메시지.
 * failed는 서버가 거절한 것, unknown은 답을 못 받아 저장됐는지 모르는 것이다.
 * reason은 요청을 기다리거나 차단이 있어 보낼 수 없다고 서버가 알려 준 이유다.
 */
export type OutgoingMessage = { clientMessageId: string; content: string; state: 'sending' | 'failed' | 'unknown'; reason?: string };

export type OutboxListener = {
  onChange: (entries: OutgoingMessage[]) => void;
  onSaved: (message: ChatMessage) => void;
  /** 더 보내도 소용없는 답(로그인 끝남, 계정 바뀜, 방에 없음)을 받아 멈췄다. */
  onStopped: (status: number) => void;
  /** 지금은 이 상대에게 보낼 수 없다는 답을 받았다. 방의 상태가 화면과 달라졌다는 뜻이다. */
  onRefused?: () => void;
};

const STOP_STATUSES = [401, 403, 404, 409];
/** 방에는 있지만 지금은 보낼 수 없다. 다음 메시지도 같은 답을 받으므로 이유를 보이고 방을 다시 읽는다. */
const REFUSED = 422;
/** 이만큼 답이 없으면 요청을 취소하고 확인하지 못했다고 알린다. 이미 서버에 닿았더라도 번호가 같아 두 번 저장되지 않는다. */
const SEND_TIMEOUT_MS = 15_000;

/** 서버가 받지 않았다고 분명히 답했는지. 5xx와 끊김은 저장된 뒤에도 생길 수 있다. */
function isRejected(status: number | undefined): boolean {
  return status !== undefined && status >= 400 && status < 500;
}

/**
 * 한 방으로 보내는 메시지의 대기열. 누른 순서대로 하나씩 보낸다.
 *
 * 화면이 아니라 여기(메모리)에 두어, 보내는 중에 다른 화면에 다녀와도 이어진다. 실패한 메시지는 자동으로
 * 다시 보내지 않는다. 한참 지나 뜻하지 않게 나가는 것을 막기 위해 사람이 고르게 한다.
 */
class Outbox {
  private entries: OutgoingMessage[] = [];
  private listeners = new Set<OutboxListener>();
  private sending = false;
  private closed = false;
  private inFlight: AbortController | null = null;

  constructor(readonly memberId: number, private readonly roomId: number) {}

  /** 지금 상태를 바로 알려 주고, 바뀔 때마다 알린다. 돌려준 함수를 부르면 멈춘다. */
  listen(listener: OutboxListener): () => void {
    this.listeners.add(listener);
    listener.onChange(this.entries);
    return () => { this.listeners.delete(listener); };
  }

  send(content: string) {
    this.enqueue({ clientMessageId: crypto.randomUUID(), content, state: 'sending' });
  }

  /** 같은 번호로 다시 보낸다. 새로 보내는 것이므로 맨 뒤로 간다. */
  retry(clientMessageId: string) {
    const entry = this.entries.find((e) => e.clientMessageId === clientMessageId && e.state !== 'sending');
    if (!entry) return;
    this.entries = this.entries.filter((e) => e !== entry);
    this.enqueue({ clientMessageId, content: entry.content, state: 'sending' });
  }

  discard(clientMessageId: string) {
    this.update(this.entries.filter((e) => e.clientMessageId !== clientMessageId));
  }

  /** 서버에서 온 메시지 중 내가 보낸 것을 대기열에서 뺀다. 실시간 수신이 전송의 답보다 먼저 올 수 있다. */
  confirm(messages: ChatMessage[]) {
    const saved = new Set(messages.filter((m) => m.sender.id === this.memberId).map((m) => m.clientMessageId));
    const rest = this.entries.filter((e) => !saved.has(e.clientMessageId));
    if (rest.length !== this.entries.length) this.update(rest);
  }

  /** 남은 것을 보내지 않고 멈춘다. 화면에는 남아 있어 다시 보낼 수 있다. */
  halt() {
    if (!this.next()) return;
    const current = this.inFlight ? this.next() : undefined;
    this.inFlight?.abort();
    this.update(this.entries.map((e) => (
      e.state !== 'sending' ? e : { ...e, state: e === current ? 'unknown' : 'failed' })));
  }

  /** 비우고 끝낸다. 보내던 요청은 취소하고, 늦은 답은 무시한다. */
  close() {
    this.closed = true;
    this.inFlight?.abort();
    this.update([]);
    this.listeners.clear();
  }

  private enqueue(entry: OutgoingMessage) {
    if (this.closed) return;
    this.update([...this.entries, entry]);
    void this.drain();
  }

  private async drain() {
    if (this.sending) return;
    this.sending = true;
    for (let next = this.next(); next; next = this.next()) {
      const result = await this.post(next);
      if (this.closed) return;
      if (result.ok) continue;
      if (result.status !== undefined && STOP_STATUSES.includes(result.status)) this.stop(result.status);
      else if (result.status === REFUSED) this.refuse(next.clientMessageId, result.message);
      else this.mark(next.clientMessageId, isRejected(result.status) ? 'failed' : 'unknown');
    }
    this.sending = false;
  }

  private next() {
    return this.entries.find((e) => e.state === 'sending');
  }

  private async post({ clientMessageId, content }: OutgoingMessage): Promise<BffResult<ChatMessage>> {
    const controller = new AbortController();
    this.inFlight = controller;
    let timer: ReturnType<typeof setTimeout> | undefined;
    // 취소해도 토큰 재발급을 기다리는 중이면 바로 끝나지 않으므로, 기다리는 것도 함께 그만둔다.
    const timeout = new Promise<BffResult<ChatMessage>>((resolve) => {
      timer = setTimeout(() => { controller.abort(); resolve({ ok: false, message: null }); }, SEND_TIMEOUT_MS);
    });
    const answer = postBff<ChatMessage>(
      `/api/bff/chat/rooms/${this.roomId}/messages`, { clientMessageId, content }, this.memberId, controller.signal,
    ).then((result) => {
      // 시간이 지나 알린 뒤에 온 답이어도 저장됐으면 반영한다.
      if (result.ok && !this.closed) this.saved(result.data as ChatMessage);
      return result;
    });
    return Promise.race([answer, timeout]).finally(() => {
      clearTimeout(timer);
      this.inFlight = null;
    });
  }

  private saved(message: ChatMessage) {
    this.listeners.forEach((l) => l.onSaved(message));
    this.confirm([message]);
  }

  private stop(status: number) {
    this.update(this.entries.map((e) => (e.state === 'sending' ? { ...e, state: 'failed' } : e)));
    this.listeners.forEach((l) => l.onStopped(status));
  }

  private refuse(clientMessageId: string, reason: string | null) {
    this.update(this.entries.map((e) => (
      e.clientMessageId === clientMessageId && e.state === 'sending' ? { ...e, state: 'failed', reason: reason ?? undefined } : e)));
    this.listeners.forEach((l) => l.onRefused?.());
  }

  private mark(clientMessageId: string, state: OutgoingMessage['state']) {
    this.update(this.entries.map((e) => (e.clientMessageId === clientMessageId && e.state === 'sending' ? { ...e, state } : e)));
  }

  private update(entries: OutgoingMessage[]) {
    this.entries = entries;
    this.listeners.forEach((l) => l.onChange(entries));
  }
}

export type { Outbox };

const outboxes = new Map<number, Outbox>();

/** 이 회원이 이 방으로 보내는 대기열. 앞서 로그인한 다른 회원의 것은 버린다. */
export function outboxFor(memberId: number, roomId: number): Outbox {
  if ([...outboxes.values()].some((box) => box.memberId !== memberId)) clearOutboxes();
  let box = outboxes.get(roomId);
  if (!box) {
    box = new Outbox(memberId, roomId);
    outboxes.set(roomId, box);
  }
  return box;
}

/** 방에서 나갔을 때. */
export function closeOutbox(roomId: number) {
  outboxes.get(roomId)?.close();
  outboxes.delete(roomId);
}

/** 로그아웃했을 때. */
export function clearOutboxes() {
  outboxes.forEach((box) => box.close());
  outboxes.clear();
}
