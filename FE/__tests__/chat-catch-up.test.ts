import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';

const getBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (...a: unknown[]) => getBff(...a) }));

import { createCatchUp } from '@/lib/chat/catchUp';

/** 서버에 저장된 메시지 번호. */
let stored: number[] = [];
let failures: (number | undefined)[] = [];
const onPage = vi.fn(); const onStopped = vi.fn();
const afters = () => getBff.mock.calls.map(([p]) => Number(/after=(\d+)/.exec(p)![1]));
const received = () => onPage.mock.calls.flatMap(([items]) => items.map((m: { id: number }) => m.id));
const start = (from: number) => createCatchUp({ roomId: 3, memberId: 9, from, onPage, onStopped });
const range = (n: number) => Array.from({ length: n }, (_, i) => i + 1);

beforeEach(() => {
  vi.useFakeTimers();
  stored = []; failures = [];
  onPage.mockReset(); onStopped.mockReset();
  getBff.mockReset().mockImplementation(async (path: string) => {
    if (failures.length) return { ok: false, status: failures.shift(), message: 'x' };
    const rows = stored.filter((id) => id > Number(/after=(\d+)/.exec(path)![1]));
    const items = rows.slice(0, 50).map((id) => ({ id }));
    return { ok: true, data: { items, nextCursor: rows.length > 50 ? items[49].id : null } };
  });
});
afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); });

describe('놓친 메시지 채우기', () => {
  it.each([[0, 1], [50, 1], [51, 2], [120, 3]])('%i개를 %i번에 빠짐없이 받는다', async (count, requests) => {
    stored = range(count);
    await start(0).run();
    expect(received()).toEqual(stored);
    expect(getBff).toHaveBeenCalledTimes(requests);
  });

  it('중간에 실패하면 받은 곳부터 이어서 하고, 간격을 늘린다', async () => {
    stored = range(60);
    const ok = getBff.getMockImplementation()!;
    let calls = 0;
    getBff.mockImplementation((p: string) => { calls += 1; if (calls === 2) failures = [503, undefined]; return ok(p); });
    await start(0).run();
    expect(received()).toHaveLength(50);
    await vi.advanceTimersByTimeAsync(1000);
    expect(calls).toBe(3);
    await vi.advanceTimersByTimeAsync(1999);
    expect(calls).toBe(3);
    await vi.advanceTimersByTimeAsync(1);
    expect(received()).toEqual(stored);
    expect(afters()).toEqual([0, 50, 50, 50]);
  });

  it('채우는 중에 또 부르면 겹치지 않고 끝난 뒤 한 번만 더 한다', async () => {
    const filler = start(0);
    const first = filler.run();
    void filler.run(); void filler.run();
    expect(getBff).toHaveBeenCalledTimes(1);
    stored = [1];
    await first;
    expect(getBff).toHaveBeenCalledTimes(2);
    expect(received()).toEqual([1]);
  });

  it('실시간으로 온 번호로는 기준을 올리지 않아 그 앞에 빠진 것도 받는다', async () => {
    stored = [11, 12, 13];
    const filler = start(10);
    filler.sawMessage(12); filler.sawMessage(13);
    await vi.advanceTimersByTimeAsync(300);
    expect(afters()).toEqual([10]);
    expect(received()).toEqual([11, 12, 13]);
    filler.sawMessage(13);
    await vi.advanceTimersByTimeAsync(300);
    expect(getBff).toHaveBeenCalledTimes(1);
  });

  it.each([401, 403, 404, 409])('%i이면 멈추고 알린다', async (status) => {
    failures = [status];
    const filler = start(0);
    await filler.run();
    await filler.run();
    await vi.advanceTimersByTimeAsync(60_000);
    expect(onStopped).toHaveBeenCalledExactlyOnceWith(status);
    expect(getBff).toHaveBeenCalledTimes(1);
  });

  it('안 보는 탭에서는 되풀이하지 않는다', async () => {
    vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden');
    failures = [503];
    await start(0).run();
    await vi.advanceTimersByTimeAsync(60_000);
    expect(getBff).toHaveBeenCalledTimes(1);
  });

  it('답이 없는 조회는 10초 뒤 취소하고 다시 한다', async () => {
    const ok = getBff.getMockImplementation()!;
    stored = [1];
    getBff.mockImplementationOnce((_p: string, _a: number, signal: AbortSignal) => new Promise((resolve) => {
      signal.addEventListener('abort', () => resolve({ ok: false, message: '취소' }));
    })).mockImplementation(ok);
    void start(0).run();
    await vi.advanceTimersByTimeAsync(11_000);
    expect(received()).toEqual([1]);
  });

  it('화면을 떠나면 늦게 온 답을 버린다', async () => {
    stored = [1];
    const filler = start(0);
    const running = filler.run();
    filler.close();
    await running;
    expect(onPage).not.toHaveBeenCalled();
  });
});
