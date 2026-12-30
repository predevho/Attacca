import { describe, it, expect, vi, afterEach, beforeEach } from 'vitest';

const jar: Record<string, string> = {};
const cookieStore = {
  set: vi.fn((n: string, v: string) => { jar[n] = v; }),
  delete: vi.fn((n: string) => { delete jar[n]; }),
  get: (n: string) => (n in jar ? { value: jar[n] } : undefined),
};

vi.mock('next/headers', () => ({ cookies: async () => cookieStore, headers: async () => new Headers() }));

beforeEach(() => { for (const k of Object.keys(jar)) delete jar[k]; vi.clearAllMocks(); });
afterEach(() => { vi.unstubAllGlobals(); });

function json(body: unknown, status: number) {
  return new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json' } });
}

describe('POST /api/bff/login', () => {
  it('로그인 성공 시 쿠키를 설정하고 ok를 반환한다', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => json(
      { success: true, data: { accessToken: 'A', refreshSession: 'R', refreshExpiresIn: 604800 }, error: null }, 200)));
    const { POST } = await import('@/app/api/bff/login/route');

    const req = new Request('http://localhost/api/bff/login', {
      method: 'POST', body: JSON.stringify({ loginId: 'u', password: 'p' }),
    });
    const res = await POST(req);

    expect(res.status).toBe(200);
    expect(jar['access_token']).toBe('A');
    expect(jar['refresh_session']).toBe('R');
  });

  it('로그인하는 브라우저를 BE에 알린다', async () => {
    const fetchMock = vi.fn(async (_url?: RequestInfo | URL, _init?: RequestInit) => json(
      { success: true, data: { accessToken: 'A', refreshSession: 'R', refreshExpiresIn: 604800 }, error: null }, 200));
    vi.stubGlobal('fetch', fetchMock);
    const { POST } = await import('@/app/api/bff/login/route');

    await POST(new Request('http://localhost/api/bff/login', {
      method: 'POST', headers: { 'user-agent': 'Chrome/143.0' }, body: '{}',
    }));

    expect((fetchMock.mock.calls[0][1] as RequestInit).headers).toMatchObject({ 'user-agent': 'Chrome/143.0', 'content-type': 'application/json' });
  });

  it('토큰이 빠진 성공 응답은 로그인으로 치지 않는다', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => json({ success: true, data: { accessToken: 'A' }, error: null }, 200)));
    const { POST } = await import('@/app/api/bff/login/route');
    const res = await POST(new Request('http://localhost/api/bff/login', { method: 'POST', body: '{}' }));
    expect(res.status).toBe(502);
    expect(jar['access_token']).toBeUndefined();
  });

  it('로그인 실패 시 쿠키 없이 에러 메시지를 반환한다', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => json(
      { success: false, data: null, error: { resultCode: '401-07', code: 'LOGIN_FAILED', message: '아이디 또는 비밀번호가 올바르지 않습니다.' } }, 401)));
    const { POST } = await import('@/app/api/bff/login/route');

    const req = new Request('http://localhost/api/bff/login', {
      method: 'POST', body: JSON.stringify({ loginId: 'u', password: 'x' }),
    });
    const res = await POST(req);
    const bodyJson = await res.json();

    expect(res.status).toBe(401);
    expect(jar['access_token']).toBeUndefined();
    expect(bodyJson.message).toBe('아이디 또는 비밀번호가 올바르지 않습니다.');
  });
});
