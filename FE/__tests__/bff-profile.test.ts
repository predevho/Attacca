// @vitest-environment node
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';

const jar: Record<string, string> = { access_token: 'A' };
const cookieStore = {
  set: vi.fn((n: string, v: string) => { jar[n] = v; }),
  delete: vi.fn((n: string) => { delete jar[n]; }),
  get: (n: string) => (n in jar ? { value: jar[n] } : undefined),
};
vi.mock('next/headers', () => ({ cookies: async () => cookieStore, headers: async () => new Headers() }));

beforeEach(() => { vi.clearAllMocks(); });
afterEach(() => { vi.unstubAllGlobals(); });

function beJson(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json' } });
}

describe('BFF 프로필 라우트', () => {
  it('PUT /api/bff/me/profile → BE로 JSON 통과', async () => {
    const fetchMock = vi.fn(async (_url?: RequestInfo | URL, _init?: RequestInit) => beJson(
      { success: true, data: { instruments: ['VIOLIN'], bio: 'hi', profileImageUrl: null }, error: null }));
    vi.stubGlobal('fetch', fetchMock);
    const { PUT } = await import('@/app/api/bff/me/profile/route');

    const req = new Request('http://localhost/api/bff/me/profile', {
      method: 'PUT', body: JSON.stringify({ instruments: ['VIOLIN'], bio: 'hi' }),
    });
    const res = await PUT(req);
    const body = await res.json();

    expect(res.status).toBe(200);
    expect(body.ok).toBe(true);
    expect(String(fetchMock.mock.calls[0][0])).toContain('/api/members/me/profile');
    const init = fetchMock.mock.calls[0][1] as RequestInit;
    expect((init.headers as Record<string, string>).Authorization).toBe('Bearer A');
  });

  it('GET /api/bff/profile-options → 선택지 반환', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => beJson(
      { success: true, data: { instruments: [{ code: 'VIOLIN', label: '바이올린' }] }, error: null })));
    const { GET } = await import('@/app/api/bff/profile-options/route');

    const res = await GET();
    const body = await res.json();

    expect(body.ok).toBe(true);
    expect(body.data.instruments[0]).toEqual({ code: 'VIOLIN', label: '바이올린' });
  });

  it('PUT /api/bff/me/profile/image → 올려 둔 파일 번호를 BE로 전달', async () => {
    const fetchMock = vi.fn(async (_url?: RequestInfo | URL, _init?: RequestInit) => beJson(
      { success: true, data: { profileImageUrl: 'http://x/img.png' }, error: null }));
    vi.stubGlobal('fetch', fetchMock);
    const { PUT } = await import('@/app/api/bff/me/profile/image/route');

    const res = await PUT(new Request('http://localhost/api/bff/me/profile/image', { method: 'PUT', body: '{"uploadId":3}' }));

    expect((await res.json()).data.profileImageUrl).toBe('http://x/img.png');
    expect(String(fetchMock.mock.calls[0][0])).toContain('/api/members/me/profile/image');
    expect((fetchMock.mock.calls[0][1] as RequestInit).body).toBe('{"uploadId":3}');
  });
});
