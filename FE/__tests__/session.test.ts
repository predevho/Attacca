import { describe, it, expect, vi, afterEach } from 'vitest';
import { authedBeFetch, reissue } from '@/lib/server/session';
import { ACCESS_COOKIE, REFRESH_COOKIE, type CookieStore } from '@/lib/server/cookies';

let requestHeaders: Record<string, string> = {};
vi.mock('next/headers', () => ({ headers: async () => new Headers(requestHeaders) }));

afterEach(() => { vi.unstubAllGlobals(); requestHeaders = {}; });

function fakeStore(access: string | null, refresh: string | null): CookieStore & { jar: Record<string, string> } {
  const jar: Record<string, string> = {};
  if (access) jar[ACCESS_COOKIE] = access;
  if (refresh) jar[REFRESH_COOKIE] = refresh;
  return {
    jar,
    set: vi.fn((n: string, v: string) => { jar[n] = v; }),
    delete: vi.fn((n: string) => { delete jar[n]; }),
    get: (n: string) => (n in jar ? { value: jar[n] } : undefined),
  };
}

function json(body: unknown, status: number) {
  return new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json' } });
}
const ok = (data: unknown) => json({ success: true, data, error: null }, 200);
const fail = (status: number) => json({ success: false, data: null, error: { message: '안내' } }, status);

/** 회원 7의 refresh. 서명은 FE가 보지 않는다. */
const REFRESH_OF_7 = `h.${Buffer.from(JSON.stringify({ sub: '7' })).toString('base64url')}.s`;

describe('authedBeFetch', () => {
  it('access가 유효하면 Bearer로 호출하고 결과를 반환한다', async () => {
    const fetchMock = vi.fn(async (_url?: RequestInfo | URL, _init?: RequestInit) => ok({ hi: 1 }));
    vi.stubGlobal('fetch', fetchMock);

    const res = await authedBeFetch(fakeStore('good-access', 'refresh'), '/api/members/me/profile');

    expect(res).toMatchObject({ ok: true, data: { hi: 1 } });
    expect((fetchMock.mock.calls[0][1]!.headers as Record<string, string>).Authorization).toBe('Bearer good-access');
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it.each([
    ['access가 끝났으면', 'expired', 1],
    ['access 쿠키가 사라졌으면', null, 0],
  ])('%s 쿠키는 그대로 두고 누구로 다시 받을지 알린다', async (_name, access, calls) => {
    const store = fakeStore(access, REFRESH_OF_7);
    const fetchMock = vi.fn(async () => fail(401));
    vi.stubGlobal('fetch', fetchMock);

    expect(await authedBeFetch(store, '/api/members/me')).toMatchObject({ ok: false, status: 401, reissueAs: '7' });
    expect(fetchMock).toHaveBeenCalledTimes(calls);
    expect(store.set).not.toHaveBeenCalled();
    expect(store.delete).not.toHaveBeenCalled();
  });

  it.each([['7', 200, 1], ['8', 409, 0], ['', 409, 0]])('회원 %s가 처음 보낸 요청을 회원 7의 쿠키로 다시 보내면 %d', async (sentBy, status, calls) => {
    requestHeaders = { 'x-attacca-account': sentBy };
    const fetchMock = vi.fn(async () => ok(null));
    vi.stubGlobal('fetch', fetchMock);

    const res = await authedBeFetch(fakeStore(REFRESH_OF_7, REFRESH_OF_7), '/api/v1/feed/posts', { method: 'POST' });

    expect(res.status).toBe(status);
    expect(res).not.toHaveProperty('reissueAs');
    expect(fetchMock).toHaveBeenCalledTimes(calls);
  });

  it('예전 형식의 refresh여도 다시 받아 보게 한다', async () => {
    expect((await authedBeFetch(fakeStore(null, 'opaque'), '/api/members/me')).reissueAs).toBe('');
  });

  it.each([null, 'expired'])('다시 받을 방법이 없으면(access=%s) 401만 돌려준다', async (access) => {
    vi.stubGlobal('fetch', vi.fn(async () => fail(401)));
    const res = await authedBeFetch(fakeStore(access, null), '/api/members/me');
    expect(res.status).toBe(401);
    expect(res.reissueAs).toBeUndefined();
  });

  it('원 요청이 5xx면 재발급을 권하지 않는다', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => fail(503)));
    const res = await authedBeFetch(fakeStore('good', REFRESH_OF_7), '/api/members/me');
    expect(res.status).toBe(503);
    expect(res.reissueAs).toBeUndefined();
  });
});

describe('reissue', () => {
  it('새 토큰을 남은 기간과 함께 심고 어느 회원인지 알린다', async () => {
    const store = fakeStore('expired', REFRESH_OF_7);
    const fetchMock = vi.fn(async (_url?: RequestInfo | URL, _init?: RequestInit) => ok({ accessToken: 'new-access', refreshSession: 'new-refresh', refreshExpiresIn: 172800 }));
    vi.stubGlobal('fetch', fetchMock);

    expect(await reissue(store)).toMatchObject({ ok: true, data: { account: '7' } });
    expect(JSON.parse(fetchMock.mock.calls[0][1]!.body as string)).toEqual({ refreshSession: REFRESH_OF_7 });
    expect(store.jar).toEqual({ [ACCESS_COOKIE]: 'new-access', [REFRESH_COOKIE]: 'new-refresh' });
    expect(store.set).toHaveBeenCalledWith(REFRESH_COOKIE, 'new-refresh', expect.objectContaining({ maxAge: 172800 }));
  });

  it('access만 오면 refresh는 그대로 둔다', async () => {
    const store = fakeStore('expired', REFRESH_OF_7);
    vi.stubGlobal('fetch', vi.fn(async () => ok({ accessToken: 'new-access', refreshSession: null, refreshExpiresIn: null })));

    expect((await reissue(store)).ok).toBe(true);
    expect(store.jar).toEqual({ [ACCESS_COOKIE]: 'new-access', [REFRESH_COOKIE]: REFRESH_OF_7 });
  });

  // 서버가 "세션이 끝났다"고 답한 것이 아니면 로그인은 아직 유효할 수 있다.
  it.each([
    ['503', async () => fail(503), 503],
    ['500', async () => fail(500), 500],
    ['429', async () => fail(429), 429],
    ['게이트웨이가 준 HTML 502', async () => new Response('<html>Bad Gateway</html>', { status: 502 }), 502],
    ['access가 빠진 200', async () => ok({ refreshSession: 'leak' }), 502],
    ['기간이 빠진 200', async () => ok({ accessToken: 'A', refreshSession: 'leak' }), 502],
    ['refresh가 빠진 200', async () => ok({ accessToken: 'A', refreshExpiresIn: 100 }), 502],
    ['연결 실패', async () => { throw new TypeError('fetch failed'); }, 0],
  ])('응답이 %s이면 쿠키를 유지하고 그 상태를 돌려준다', async (_name, answer, status) => {
    const store = fakeStore('expired', REFRESH_OF_7);
    vi.stubGlobal('fetch', vi.fn(answer));

    const res = await reissue(store);

    expect(res).toMatchObject({ ok: false, status, data: null });
    expect(res.message).toBeTruthy();
    expect(store.jar).toEqual({ [ACCESS_COOKIE]: 'expired', [REFRESH_COOKIE]: REFRESH_OF_7 });
  });

  it('BE가 401로 답하면 쿠키를 지운다', async () => {
    const store = fakeStore('expired', REFRESH_OF_7);
    vi.stubGlobal('fetch', vi.fn(async () => fail(401)));

    expect((await reissue(store)).status).toBe(401);
    expect(store.jar).toEqual({});
  });

  it('refresh가 없으면 BE를 부르지 않고 401로 답한다', async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    expect((await reissue(fakeStore('expired', null))).status).toBe(401);
    expect(fetchMock).not.toHaveBeenCalled();
  });
});
