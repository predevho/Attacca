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

describe('BFF 알림 라우트', () => {
  it('목록은 커서를 그대로 전달한다', async () => {
    const { GET } = await import('@/app/api/bff/notifications/route');
    await GET(new Request('http://x/api/bff/notifications?cursor=c1'));
    expect(sent().url).toMatch(/\/api\/v1\/notifications\?cursor=c1$/);
  });

  it('읽지 않은 수', async () => {
    const { GET } = await import('@/app/api/bff/notifications/unread-count/route');
    await GET();
    expect(sent().url).toMatch(/\/api\/v1\/notifications\/unread-count$/);
  });

  it('한 건 읽음은 번호가 경로를 벗어나지 못한다', async () => {
    const { POST } = await import('@/app/api/bff/notifications/[id]/read/route');
    await POST(new Request('http://x', { method: 'POST' }), { params: Promise.resolve({ id: '../7' }) });
    expect(sent()).toMatchObject({ method: 'POST', url: expect.stringMatching(/\/notifications\/\.\.%2F7\/read$/) });
  });

  it('모두 읽음은 어디까지인지 전달한다', async () => {
    const { POST } = await import('@/app/api/bff/notifications/read-all/route');
    await POST(new Request('http://x', { method: 'POST', body: '{"upToId":9}' }));
    expect(sent()).toMatchObject({ method: 'POST', body: '{"upToId":9}', url: expect.stringMatching(/\/notifications\/read-all$/) });
  });

  it('메일 설정을 읽고 바꾼다', async () => {
    const { GET } = await import('@/app/api/bff/notifications/email-settings/route');
    await GET();
    expect(sent().url).toMatch(/\/email-settings$/);
    fetchMock.mockClear();
    const { PUT } = await import('@/app/api/bff/notifications/email-settings/[topic]/route');
    await PUT(new Request('http://x', { method: 'PUT', body: '{"enabled":false}' }), { params: Promise.resolve({ topic: 'NICKNAME' }) });
    expect(sent()).toMatchObject({ method: 'PUT', body: '{"enabled":false}', url: expect.stringMatching(/\/email-settings\/NICKNAME$/) });
  });
});
