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
  return { url: String(url), method: init?.method ?? 'GET' };
};

describe('BFF 차단 라우트', () => {
  it.each(['GET', 'PUT', 'DELETE'] as const)('%s은 번호가 경로를 벗어나지 못한다', async (method) => {
    const route = await import('@/app/api/bff/members/[id]/block/route');
    await route[method](new Request('http://x', { method }), { params: Promise.resolve({ id: '../7' }) });
    expect(sent()).toEqual({ method, url: expect.stringMatching(/\/api\/v1\/members\/\.\.%2F7\/block$/) });
  });

  it('목록은 커서를 그대로 전달한다', async () => {
    const { GET } = await import('@/app/api/bff/members/me/blocks/route');
    await GET(new Request('http://x/api/bff/members/me/blocks?cursor=9'));
    expect(sent().url).toMatch(/\/api\/v1\/members\/me\/blocks\?cursor=9$/);
  });
});

describe('BFF 팔로우 라우트', () => {
  it.each(['GET', 'PUT', 'DELETE'] as const)('%s은 번호가 경로를 벗어나지 못한다', async (method) => {
    const route = await import('@/app/api/bff/members/[id]/follow/route');
    await route[method](new Request('http://x', { method }), { params: Promise.resolve({ id: '../7' }) });
    expect(sent()).toEqual({ method, url: expect.stringMatching(/\/api\/v1\/members\/\.\.%2F7\/follow$/) });
  });

  it.each(['following', 'followers'] as const)('%s 목록은 커서를 그대로 전달한다', async (kind) => {
    const { GET } = kind === 'following'
      ? await import('@/app/api/bff/members/me/following/route') : await import('@/app/api/bff/members/me/followers/route');
    await GET(new Request(`http://x/api/bff/members/me/${kind}?cursor=9`));
    expect(sent().url).toMatch(new RegExp(`/api/v1/members/me/${kind}\\?cursor=9$`));
  });

  it('수', async () => {
    const { GET } = await import('@/app/api/bff/members/me/follow-counts/route');
    await GET();
    expect(sent().url).toMatch(/\/api\/v1\/members\/me\/follow-counts$/);
  });
});
