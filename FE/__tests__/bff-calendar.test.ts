import { beforeEach, describe, expect, it, vi } from 'vitest';

const beFetch = vi.fn();
vi.mock('@/lib/server/beClient', () => ({ beFetch: (path: string) => beFetch(path) }));

import { GET } from '@/app/api/bff/public/calendar/route';

const request = () => new Request('http://x/api/bff/public/calendar?from=2027-01-01T00:00:00&to=2027-02-01T00:00:00');
const performance = (id: number) => ({ id, title: `공연${id}`, performedAt: `2027-01-${id > 50 ? 31 : 10}T19:30:00`, venue: '홀' });
const ok = (data: unknown) => ({ ok: true, status: 200, message: null, data });
const notices = (content: unknown[], page = 0, last = true) => ok({ content, page, last });
const performances = (items: unknown[], nextCursor: string | null = null) => ok({ items, nextCursor });

beforeEach(() => vi.clearAllMocks());

describe('달력 합본', () => {
  it('한 쪽에 다 담기지 않으면 끝까지 읽는다', async () => {
    beFetch.mockImplementation(async (path: string) => {
      if (path.includes('/notices')) return notices([]);
      return path.includes('&cursor=C%2B') ? performances([performance(51)]) : performances(Array.from({ length: 50 }, (_, i) => performance(i + 1)), 'C+');
    });
    const body = await (await GET(request())).json();
    expect(body.data).toHaveLength(51);
    expect(body.data.at(-1).title).toBe('공연51');
  });

  it('공지는 쪽 번호로 끝까지 읽는다', async () => {
    const notice = (id: number) => ({ id, title: `공지${id}`, scheduledAt: '2027-01-05T10:00:00', place: null });
    beFetch.mockImplementation(async (path: string) => {
      if (path.includes('/performances')) return performances([]);
      return path.includes('&page=1') ? notices([notice(2)], 1) : notices([notice(1)], 0, false);
    });
    const body = await (await GET(request())).json();
    expect(body.data.map((entry: { title: string }) => entry.title)).toEqual(['공지1', '공지2']);
  });

  it('둘째 쪽이 실패하면 일부만 보여 주지 않고 실패로 답한다', async () => {
    beFetch.mockImplementation(async (path: string) => {
      if (path.includes('/notices')) return notices([]);
      return !path.includes('&cursor=') ? performances([performance(1)], 'C') : { ok: false, status: 0, data: null, message: null };
    });
    expect((await GET(request())).status).toBe(502);
  });

  it('끝이 없는 응답에 매달리지 않는다', async () => {
    beFetch.mockImplementation(async (path: string) => (path.includes('/notices') ? notices([], 0, false) : performances([performance(1)], 'C')));
    expect((await GET(request())).status).toBe(502);
    expect(beFetch).toHaveBeenCalledTimes(20);
  });
});
