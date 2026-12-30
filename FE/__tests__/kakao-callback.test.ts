// @vitest-environment node
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { ticketIdOf } from '@/lib/server/ticketId';

const jar: Record<string, string> = {};
const cookieStore = {
  set: vi.fn((n: string, v: string) => { jar[n] = v; }),
  delete: vi.fn((n: string) => { delete jar[n]; }),
  get: (n: string) => (n in jar ? { value: jar[n] } : undefined),
};
vi.mock('next/headers', () => ({ cookies: async () => cookieStore, headers: async () => new Headers() }));

const OLD_ENV = { ...process.env };
beforeEach(() => {
  for (const k of Object.keys(jar)) delete jar[k];
  vi.clearAllMocks();
  process.env = { ...OLD_ENV, KAKAO_REDIRECT_URI: 'http://localhost:3000/api/bff/oauth/kakao/callback' };
});
afterEach(() => { process.env = { ...OLD_ENV }; vi.unstubAllGlobals(); });

function beJson(body: unknown, status: number) {
  return new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json' } });
}
/**
 * Location 헤더를 **있는 그대로** 돌려준다.
 *
 * 예전에는 pathname+search 만 뽑아 비교해서, 호스트가 틀려도 통과했다.
 * 그 탓에 운영에서 `https://0.0.0.0:3000/feed` 로 리다이렉트하던 것을 놓쳤다
 * (2026-09-08 발견). 콜백은 전부 사이트 내부로 가므로 상대 경로여야 한다.
 */
function locationOf(res: Response) {
  return res.headers.get('location')!;
}

const CALLBACK = 'http://localhost:3000/api/bff/oauth/kakao/callback';

async function callback(query: string) {
  const { GET } = await import('@/app/api/bff/oauth/kakao/callback/route');
  return locationOf(await GET(new Request(`${CALLBACK}?${query}`)));
}

/** 화면이 로그인을 마치는 요청. 갈 곳을 돌려준다. */
async function complete() {
  const { POST } = await import('@/app/api/bff/oauth/kakao/complete/route');
  const res = await POST(new Request('http://localhost:3000/api/bff/oauth/kakao/complete', { method: 'POST', headers: { 'user-agent': 'Chrome' } }));
  const text = await res.text();
  expect(text).not.toMatch(/accessToken|refreshSession|onboardingTicket|linkTicket/);
  return JSON.parse(text).data.to as string;
}

describe('GET /api/bff/oauth/kakao/callback', () => {
  it('state가 맞으면 code를 맡기고 로그인을 마칠 화면으로 보낸다. 로그인 쿠키는 건드리지 않는다', async () => {
    Object.assign(jar, { oauth_state: 'S', oauth_next: '/chat', access_token: '앞', refresh_session: '앞' });
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);

    expect(await callback('code=c&state=S')).toBe('/login/kakao');

    expect(jar).toEqual({ oauth_code: 'c', oauth_next: '/chat', access_token: '앞', refresh_session: '앞' });
    expect(cookieStore.set).toHaveBeenCalledWith('oauth_code', 'c', expect.objectContaining({ httpOnly: true, maxAge: 60 }));
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('state 불일치 → /login?error=state. 다른 탭에서 진행 중인 로그인을 깨지 않는다', async () => {
    jar['oauth_state'] = 'S';
    expect(await callback('code=c&state=WRONG')).toBe('/login?error=state');
    expect(jar).toEqual({ oauth_state: 'S' });
  });

  it('취소하고 돌아와도 가려던 곳을 잃지 않는다', async () => {
    Object.assign(jar, { oauth_state: 'S', oauth_next: '/performances/new' });
    expect(await callback('error=access_denied&state=S')).toBe('/login?error=kakao_cancelled&next=%2Fperformances%2Fnew');
    expect(jar).toEqual({});
  });

  it('code가 없으면 /login?error=oauth', async () => {
    jar['oauth_state'] = 'S';
    expect(await callback('state=S')).toBe('/login?error=oauth');
    expect(jar).toEqual({});
  });
});

describe('POST /api/bff/oauth/kakao/complete', () => {
  const LOGIN = { accessToken: 'A', refreshSession: 'R', refreshExpiresIn: 604800 };

  it('맡겨 둔 code로 로그인하고 가려던 곳을 알린다. code는 한 번만 쓴다', async () => {
    Object.assign(jar, { oauth_code: 'c', oauth_next: '/chat?room=1' });
    const fetchMock = vi.fn(async (_url?: RequestInfo | URL, _init?: RequestInit) => beJson({ success: true, data: LOGIN, error: null }, 200));
    vi.stubGlobal('fetch', fetchMock);

    expect(await complete()).toBe('/chat?room=1');
    expect(jar).toEqual({ access_token: 'A', refresh_session: 'R' });
    expect(JSON.parse(fetchMock.mock.calls[0][1]!.body as string)).toMatchObject({ code: 'c' });

    expect(await complete()).toBe('/login?error=oauth');
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(jar).toEqual({ access_token: 'A', refresh_session: 'R' });
  });

  it.each(['//evil.example', '/\\evil.example', 'https://evil.example'])('사이트 밖 주소(%s)로는 보내지 않는다', async (next) => {
    Object.assign(jar, { oauth_code: 'c', oauth_next: next });
    vi.stubGlobal('fetch', vi.fn(async () => beJson({ success: true, data: LOGIN, error: null }, 200)));
    expect(await complete()).toBe('/');
  });

  it.each([
    ['교환 실패', 502, 'OAUTH_PROVIDER_ERROR', '/login?error=oauth&next=%2Fchat'],
    ['탈퇴 기한이 지난 회원', 409, 'WITHDRAWAL_IN_PROGRESS', '/login?error=withdrawal_closed&next=%2Fchat'],
    ['비밀번호가 없는 같은 이메일의 회원', 409, 'OAUTH_LINK_REQUIRED', '/login?error=oauth_link&next=%2Fchat'],
  ])('%s이면 이유와 함께 로그인 화면으로 보낸다', async (_name, status, code, expected) => {
    Object.assign(jar, { oauth_code: 'c', oauth_next: '/chat' });
    vi.stubGlobal('fetch', vi.fn(async () => beJson({ success: false, data: null, error: { code, message: '안내' } }, status)));
    expect(await complete()).toBe(expected);
    expect(jar).toEqual({});
  });

  it('같은 이메일의 회원이 있으면 티켓을 쿠키에 맡기고 비밀번호 화면으로 보낸다. 지금 로그인은 그대로다', async () => {
    Object.assign(jar, { oauth_code: 'c', oauth_next: '/chat', oauth_link: '앞 티켓', access_token: '앞' });
    vi.stubGlobal('fetch', vi.fn(async () => beJson({ success: true, data: { linkTicket: 'L', isNewMember: false }, error: null }, 200)));
    expect(await complete()).toBe('/login/link?next=%2Fchat');
    expect(jar).toEqual({ oauth_link: 'L', access_token: '앞' });
    expect(cookieStore.set).toHaveBeenCalledWith('oauth_link', 'L', expect.objectContaining({ httpOnly: true, maxAge: 600 }));
  });

  it('탈퇴를 신청한 회원이면 취소 티켓을 맡기고 취소할지 묻는 화면으로 보낸다', async () => {
    Object.assign(jar, { oauth_code: 'c', oauth_next: '/chat' });
    vi.stubGlobal('fetch', vi.fn(async () => beJson({ success: true, data: { withdrawalTicket: 'W', withdrawalDeadline: '2027-01-06T19:30:00' }, error: null }, 200)));
    expect(await complete()).toBe('/login/withdrawal?next=%2Fchat');
    expect(jar).toEqual({ withdrawal_ticket: JSON.stringify({ ticket: 'W', deadline: '2027-01-06T19:30:00' }) });
  });

  it('처음 온 회원은 가입권만 심고 닉네임 화면으로 보낸다. 앞 계정의 refresh는 남기지 않는다', async () => {
    Object.assign(jar, { oauth_code: 'c', oauth_next: '/chat', refresh_session: '앞 계정' });
    vi.stubGlobal('fetch', vi.fn(async () => beJson({ success: true, data: { onboardingTicket: 'T', isNewMember: true }, error: null }, 200)));
    expect(await complete()).toBe('/signup/nickname?next=%2Fchat');
    expect(jar).toEqual({ access_token: 'T' });
  });
});

describe('POST /api/bff/oauth/link', () => {
  async function link(ticketId = ticketIdOf('L')) {
    const { POST } = await import('@/app/api/bff/oauth/link/route');
    const res = await POST(new Request('http://localhost:3000/api/bff/oauth/link', { method: 'POST', body: JSON.stringify({ password: 'pw', ticketId }) }));
    const body = await res.json();
    expect(JSON.stringify(body)).not.toMatch(/accessToken|refreshSession/);
    return { status: res.status, body };
  }

  it('쿠키의 티켓과 비밀번호를 보내 로그인하고 티켓을 지운다', async () => {
    jar.oauth_link = 'L';
    const fetchMock = vi.fn(async (_url?: RequestInfo | URL, _init?: RequestInit) => beJson({ success: true, data: { accessToken: 'A', refreshSession: 'R', refreshExpiresIn: 604800 }, error: null }, 200));
    vi.stubGlobal('fetch', fetchMock);
    expect(await link()).toEqual({ status: 200, body: { ok: true, message: null } });
    expect(JSON.parse(fetchMock.mock.calls[0][1]!.body as string)).toEqual({ linkTicket: 'L', password: 'pw' });
    expect(jar).toEqual({ access_token: 'A', refresh_session: 'R' });
  });

  it.each([[401, 'LOGIN_FAILED'], [429, 'TOO_MANY_PASSWORD_ATTEMPTS'], [503, 'TOKEN_STORE_UNAVAILABLE']])('%d(%s)이면 이유를 알리고 다시 해 볼 수 있게 티켓을 남긴다', async (status, code) => {
    jar.oauth_link = 'L';
    vi.stubGlobal('fetch', vi.fn(async () => beJson({ success: false, data: null, error: { code, message: '안내' } }, status)));
    expect(await link()).toEqual({ status, body: { ok: false, message: '안내' } });
    expect(jar).toEqual({ oauth_link: 'L' });
  });

  it.each([['OAUTH_LINK_EXPIRED', 'oauth_link_expired'], ['OAUTH_LOGIN_CONFLICT', 'oauth']])('%s이면 티켓을 버리고 처음부터 하게 한다', async (code, restart) => {
    jar.oauth_link = 'L';
    vi.stubGlobal('fetch', vi.fn(async () => beJson({ success: false, data: null, error: { code, message: '안내' } }, 401)));
    expect((await link()).body.data).toEqual({ restart });
    expect(jar).toEqual({});
  });

  it('다른 탭에서 새로 시작한 티켓에는 비밀번호를 대조하지 않고, 그 티켓을 남긴다', async () => {
    jar.oauth_link = '다른 탭';
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    expect((await link()).body.data).toEqual({ restart: 'oauth_link_expired' });
    expect(fetchMock).not.toHaveBeenCalled();
    expect(jar).toEqual({ oauth_link: '다른 탭' });
  });

  it('티켓이 없으면 서버를 부르지 않는다', async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    expect((await link()).body.data).toEqual({ restart: 'oauth_link_expired' });
    expect(fetchMock).not.toHaveBeenCalled();
  });
});
