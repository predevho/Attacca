// @vitest-environment node
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { okFetch } from './helpers/fetchMock';

vi.mock('next/headers', () => ({
  cookies: async () => ({ get: (n: string) => (n === 'access_token' ? { value: 'A' } : undefined), set: vi.fn(), delete: vi.fn() }),
  headers: async () => new Headers(),
}));

let fetchMock: ReturnType<typeof okFetch>;
beforeEach(() => { fetchMock = okFetch(); vi.stubGlobal('fetch', fetchMock); });
afterEach(() => vi.unstubAllGlobals());

const sent = () => {
  const [url, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit | undefined];
  return { url: String(url), method: init?.method ?? 'GET', body: init?.body };
};

describe('BFF 신고 라우트', () => {
  it('신고를 그대로 전달한다', async () => {
    const { POST } = await import('@/app/api/bff/reports/route');
    await POST(new Request('http://x', { method: 'POST', body: '{"targetId":1}' }));
    expect(sent()).toMatchObject({ method: 'POST', body: '{"targetId":1}', url: expect.stringMatching(/\/api\/v1\/reports$/) });
  });

  it.each(['open', 'hidden'] as const)('%s 목록은 커서를 전달한다', async (view) => {
    const { GET } = view === 'open' ? await import('@/app/api/bff/admin/reports/open/route') : await import('@/app/api/bff/admin/reports/hidden/route');
    await GET(new Request('http://x/?cursor=9'));
    expect(sent().url).toMatch(new RegExp(`/api/v1/admin/reports/${view}\\?cursor=9$`));
  });

  it('처리할 건수', async () => {
    const { GET } = await import('@/app/api/bff/admin/reports/open/count/route');
    await GET();
    expect(sent().url).toMatch(/\/api\/v1\/admin\/reports\/open\/count$/);
  });

  it('대상 주소는 경로를 벗어나지 못한다', async () => {
    const { GET } = await import('@/app/api/bff/admin/reports/targets/[type]/[id]/route');
    await GET(new Request('http://x'), { params: Promise.resolve({ type: '..', id: '../7' }) });
    expect(sent().url).not.toMatch(/\/\.\.\/7/);
  });

  it('처리를 전달한다', async () => {
    const { POST } = await import('@/app/api/bff/admin/reports/targets/[type]/[id]/decisions/route');
    await POST(new Request('http://x', { method: 'POST', body: '{"action":"HIDE"}' }), { params: Promise.resolve({ type: 'PERFORMANCE', id: '7' }) });
    expect(sent()).toMatchObject({ method: 'POST', body: '{"action":"HIDE"}', url: expect.stringMatching(/\/targets\/PERFORMANCE\/7\/decisions$/) });
  });
});
