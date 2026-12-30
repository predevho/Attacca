import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';

const postBff = vi.fn();
vi.mock('@/lib/api', () => ({ postBff: (...a: unknown[]) => postBff(...a) }));

import { clearOutboxes, closeOutbox, outboxFor, type Outbox, type OutgoingMessage } from '@/lib/chat/outbox';

type Body = { clientMessageId: string; content: string };
/** 답을 기다리는 요청들. 테스트가 직접 답한다. */
let waiting: { body: Body; answer: (r: unknown) => Promise<void> }[] = [];
const flush = () => vi.advanceTimersByTimeAsync(0);
const saved = (id: number, body: Body, senderId = 9) => (
  { id, roomId: 3, sender: { id: senderId, nickname: '나', verified: false }, createdAt: '', ...body });

function watch(box: Outbox) {
  const seen = { entries: [] as OutgoingMessage[], saved: [] as number[], stopped: [] as number[] };
  box.listen({
    onChange: (entries) => { seen.entries = entries; },
    onSaved: (m) => seen.saved.push(m.id),
    onStopped: (status) => seen.stopped.push(status),
  });
  return seen;
}
const contents = (seen: { entries: OutgoingMessage[] }) => seen.entries.map((e) => `${e.content}:${e.state}`);

beforeEach(() => {
  vi.useFakeTimers();
  clearOutboxes();
  waiting = [];
  postBff.mockReset().mockImplementation((_p: string, body: Body) => new Promise((resolve) => {
    waiting.push({ body, answer: async (r) => { resolve(r); await flush(); } });
  }));
});
afterEach(() => { vi.useRealTimers(); });

describe('보내기 대기열', () => {
  it('앞 메시지의 답을 받은 뒤 다음 것을 보낸다', async () => {
    const box = outboxFor(9, 3); const seen = watch(box);
    box.send('1'); box.send('2');
    expect(waiting).toHaveLength(1);
    await waiting[0].answer({ ok: true, data: saved(11, waiting[0].body) });
    expect(waiting[1].body.content).toBe('2');
    expect(seen.saved).toEqual([11]);
    expect(contents(seen)).toEqual(['2:sending']);
  });

  it('하나가 실패해도 다음 것은 보내고, 다시 보내면 같은 번호로 맨 뒤에 선다', async () => {
    const box = outboxFor(9, 3); const seen = watch(box);
    box.send('1'); box.send('2');
    await waiting[0].answer({ ok: false, status: 400, message: 'x' });
    expect(contents(seen)).toEqual(['1:failed', '2:sending']);
    box.retry(waiting[0].body.clientMessageId);
    expect(contents(seen)).toEqual(['2:sending', '1:sending']);
    await waiting[1].answer({ ok: true, data: saved(12, waiting[1].body) });
    expect(waiting[2].body).toEqual(waiting[0].body);
  });

  it('답이 오지 않으면 취소하고 확인하지 못했다고 알리며, 늦게라도 저장됐다는 답이 오면 지운다', async () => {
    const box = outboxFor(9, 3); const seen = watch(box);
    box.send('1');
    await vi.advanceTimersByTimeAsync(15_000);
    expect(contents(seen)).toEqual(['1:unknown']);
    expect((postBff.mock.calls[0][3] as AbortSignal).aborted).toBe(true);
    await waiting[0].answer({ ok: true, data: saved(11, waiting[0].body) });
    expect(seen.entries).toEqual([]);
    expect(seen.saved).toEqual([11]);
  });

  it.each([401, 403, 404, 409])('%i이면 나머지를 보내지 않고 멈춘다', async (status) => {
    const box = outboxFor(9, 3); const seen = watch(box);
    box.send('1'); box.send('2');
    await waiting[0].answer({ ok: false, status, message: 'x' });
    expect(waiting).toHaveLength(1);
    expect(contents(seen)).toEqual(['1:failed', '2:failed']);
    expect(seen.stopped).toEqual([status]);
  });

  it.each([503, undefined])('%s이면 저장됐는지 모르는 것으로 두고 다시 보낼 수 있다', async (status) => {
    const box = outboxFor(9, 3); const seen = watch(box);
    box.send('1');
    await waiting[0].answer({ ok: false, status, message: 'x' });
    expect(contents(seen)).toEqual(['1:unknown']);
    box.retry(waiting[0].body.clientMessageId);
    expect(waiting[1].body).toEqual(waiting[0].body);
  });

  it('멈추면 보내던 것을 취소하고 남은 것을 보내지 않지만, 다시 보낼 수는 있다', async () => {
    const box = outboxFor(9, 3); const seen = watch(box);
    box.send('1'); box.send('2');
    box.halt();
    expect((postBff.mock.calls[0][3] as AbortSignal).aborted).toBe(true);
    await waiting[0].answer({ ok: false, message: '취소' });
    expect(waiting).toHaveLength(1);
    expect(contents(seen)).toEqual(['1:unknown', '2:failed']);
    box.retry(waiting[0].body.clientMessageId);
    expect(waiting).toHaveLength(2);
  });

  it('저장됐는지 모르는 것은 다음 메시지가 거절돼도 모르는 것으로 남는다', async () => {
    const box = outboxFor(9, 3); const seen = watch(box);
    box.send('1'); box.send('2');
    await waiting[0].answer({ ok: false, message: '끊김' });
    await waiting[1].answer({ ok: false, status: 401, message: 'x' });
    expect(contents(seen)).toEqual(['1:unknown', '2:failed']);
  });

  it('지금은 보낼 수 없다는 답이면 이유를 남기고 방을 다시 읽게 한다. 다시 보내면 이유를 지운다', async () => {
    const box = outboxFor(9, 3); const seen = watch(box);
    const onRefused = vi.fn();
    box.listen({ onChange: () => {}, onSaved: () => {}, onStopped: () => {}, onRefused });
    box.send('1');
    await waiting[0].answer({ ok: false, status: 422, message: '지금은 보낼 수 없습니다.' });
    expect(seen.entries[0]).toMatchObject({ state: 'failed', reason: '지금은 보낼 수 없습니다.' });
    expect(onRefused).toHaveBeenCalledOnce();
    expect(seen.stopped).toEqual([]);
    box.retry(seen.entries[0].clientMessageId);
    expect(seen.entries[0]).not.toHaveProperty('reason');
  });

  it('남이 같은 번호를 썼어도 내 것으로 여기지 않는다', () => {
    const box = outboxFor(9, 3); const seen = watch(box);
    box.send('1');
    box.confirm([saved(11, waiting[0].body, 2)]);
    expect(contents(seen)).toEqual(['1:sending']);
  });

  it('방끼리 섞이지 않고, 같은 방은 다시 열어도 이어진다', () => {
    outboxFor(9, 3).send('셋째 방');
    outboxFor(9, 4).send('넷째 방');
    expect(contents(watch(outboxFor(9, 3)))).toEqual(['셋째 방:sending']);
    expect(postBff.mock.calls.map(([path]) => path)).toEqual(['/api/bff/chat/rooms/3/messages', '/api/bff/chat/rooms/4/messages']);
  });

  it.each([
    ['로그아웃하면', () => clearOutboxes()],
    ['방에서 나가면', () => closeOutbox(3)],
    ['다른 회원이 로그인하면', () => { outboxFor(8, 5); }],
  ])('%s 비우고, 남은 것을 보내지 않고, 늦은 답도 무시한다', async (_name, leave) => {
    const box = outboxFor(9, 3); const seen = watch(box);
    box.send('1'); box.send('2');
    leave();
    await waiting[0].answer({ ok: true, data: saved(11, waiting[0].body) });
    box.send('3');
    expect(waiting).toHaveLength(1);
    expect(seen.saved).toEqual([]);
    expect(watch(outboxFor(9, 3)).entries).toEqual([]);
  });
});
