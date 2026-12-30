// @vitest-environment node
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { okFetch } from './helpers/fetchMock';

const jar: Record<string, string> = { access_token: 'A' };
const cookieStore = {
  set: vi.fn((n: string, v: string) => { jar[n] = v; }),
  delete: vi.fn((n: string) => { delete jar[n]; }),
  get: (n: string) => (n in jar ? { value: jar[n] } : undefined),
};
vi.mock('next/headers', () => ({ cookies: async () => cookieStore, headers: async () => new Headers() }));
beforeEach(() => { vi.clearAllMocks(); jar.access_token = 'A'; delete jar.refresh_session; });
afterEach(() => vi.unstubAllGlobals());

function beJson(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json' } });
}

describe('BFF 채팅 라우트', () => {
  it('GET 방 목록은 page 쿼리 전달', async () => {
    const f = vi.fn(async (_url?: RequestInfo | URL, _init?: RequestInit) => beJson({ success: true, data: { content: [], number: 0, totalPages: 0, last: true }, error: null }));
    vi.stubGlobal('fetch', f);
    const { GET } = await import('@/app/api/bff/chat/rooms/route');
    await GET(new Request('http://x/api/bff/chat/rooms?page=1'));
    const url = String(f.mock.calls[0][0]);
    expect(url).toContain('/api/v1/chat/rooms');
    expect(url).toContain('page=1');
  });

  it('POST 방 생성은 본문 전달', async () => {
    const f = vi.fn(async (_url?: RequestInfo | URL, _init?: RequestInit) => beJson({ success: true, data: { id: 3 }, error: null }));
    vi.stubGlobal('fetch', f);
    const { POST } = await import('@/app/api/bff/chat/rooms/route');
    await POST(new Request('http://x', { method: 'POST', body: JSON.stringify({ type: 'DIRECT', participantIds: [7] }) }));
    expect((f.mock.calls[0][1] as RequestInit).method).toBe('POST');
    expect(String(f.mock.calls[0][0])).toContain('/api/v1/chat/rooms');
  });

  it('GET 상세는 단건 경로', async () => {
    const f = okFetch(); vi.stubGlobal('fetch', f);
    const { GET } = await import('@/app/api/bff/chat/rooms/[id]/route');
    await GET(new Request('http://x'), { params: Promise.resolve({ id: '3' }) });
    expect(String(f.mock.calls[0][0])).toContain('/api/v1/chat/rooms/3');
  });

  it('GET 이력은 cursor/size 쿼리 전달', async () => {
    const f = vi.fn(async (_url?: RequestInfo | URL, _init?: RequestInit) => beJson({ success: true, data: { items: [], nextCursor: null }, error: null }));
    vi.stubGlobal('fetch', f);
    const { GET } = await import('@/app/api/bff/chat/rooms/[id]/messages/route');
    await GET(new Request('http://x/api/bff/chat/rooms/3/messages?cursor=10&size=20'), { params: Promise.resolve({ id: '3' }) });
    const url = String(f.mock.calls[0][0]);
    expect(url).toContain('/api/v1/chat/rooms/3/messages');
    expect(url).toContain('cursor=10');
  });

  it('POST 메시지는 본문 전달, GET은 after 전달', async () => {
    const f = okFetch(); vi.stubGlobal('fetch', f);
    const { GET, POST } = await import('@/app/api/bff/chat/rooms/[id]/messages/route');
    const params = { params: Promise.resolve({ id: '3' }) };
    const body = JSON.stringify({ clientMessageId: 'u', content: '안녕' });
    await POST(new Request('http://x', { method: 'POST', body }), params);
    await GET(new Request('http://x/m?after=7&size=50'), params);
    expect(String(f.mock.calls[0][0])).toMatch(/\/api\/v1\/chat\/rooms\/3\/messages$/);
    expect(f.mock.calls[0][1]).toMatchObject({ method: 'POST', body });
    expect(String(f.mock.calls[1][0])).toContain('/api/v1/chat/rooms/3/messages?after=7&size=50');
  });

  it.each(['accept', 'decline'] as const)('요청 %s은 그 방의 경로로 POST한다', async (action) => {
    const f = okFetch(); vi.stubGlobal('fetch', f);
    const { POST } = action === 'accept' ? await import('@/app/api/bff/chat/rooms/[id]/accept/route') : await import('@/app/api/bff/chat/rooms/[id]/decline/route');
    await POST(new Request('http://x', { method: 'POST' }), { params: Promise.resolve({ id: '3' }) });
    expect(String(f.mock.calls[0][0])).toMatch(new RegExp(`/api/v1/chat/rooms/3/${action}$`));
    expect(f.mock.calls[0][1]).toMatchObject({ method: 'POST' });
  });

  it('요청 목록은 cursor를 전달하고 수는 따로 읽는다', async () => {
    const f = okFetch(); vi.stubGlobal('fetch', f);
    await (await import('@/app/api/bff/chat/requests/route')).GET(new Request('http://x/r?cursor=abc'));
    await (await import('@/app/api/bff/chat/requests/count/route')).GET();
    expect(String(f.mock.calls[0][0])).toMatch(/\/api\/v1\/chat\/requests\?cursor=abc$/);
    expect(String(f.mock.calls[1][0])).toMatch(/\/api\/v1\/chat\/requests\/count$/);
  });

  it('단체방 초대는 목록, 수락, 거절 경로가 따로다', async () => {
    const f = okFetch(); vi.stubGlobal('fetch', f);
    const params = { params: Promise.resolve({ id: '3', invitationId: '8' }) };
    const post = () => new Request('http://x', { method: 'POST' });
    await (await import('@/app/api/bff/chat/invitations/route')).GET(new Request('http://x/i?cursor=5'));
    await (await import('@/app/api/bff/chat/rooms/[id]/invitations/[invitationId]/accept/route')).POST(post(), params);
    await (await import('@/app/api/bff/chat/rooms/[id]/invitations/[invitationId]/decline/route')).POST(post(), params);
    expect(f.mock.calls.map(([url]) => String(url).replace(/^.*\/api\/v1\/chat/, ''))).toEqual([
      '/invitations?cursor=5', '/rooms/3/invitations/8/accept', '/rooms/3/invitations/8/decline']);
  });

  it('POST 읽음은 본문 전달', async () => {
    const f = okFetch(); vi.stubGlobal('fetch', f);
    const { POST } = await import('@/app/api/bff/chat/rooms/[id]/read/route');
    await POST(new Request('http://x', { method: 'POST', body: JSON.stringify({ lastReadMessageId: 9 }) }), { params: Promise.resolve({ id: '3' }) });
    expect(String(f.mock.calls[0][0])).toContain('/api/v1/chat/rooms/3/read');
    expect((f.mock.calls[0][1] as RequestInit).method).toBe('POST');
  });

  const tokenWith = (claims: object) => `h.${Buffer.from(JSON.stringify(claims)).toString('base64url')}.s`;

  it('ws-token은 가입을 마치지 않은 사람의 임시 토큰을 주지 않고 401로 멈추게 한다', async () => {
    jar.access_token = tokenWith({ sub: '1' });
    vi.stubGlobal('fetch', okFetch());
    const { GET } = await import('@/app/api/bff/chat/ws-token/route');
    const res = await GET();
    expect(res.status).toBe(401);
    expect(await res.json()).toEqual({ ok: false, message: '가입을 마친 뒤 이용할 수 있습니다.' });
  });

  it('ws-token은 access 쿠키가 있으면 토큰 반환', async () => {
    jar.access_token = tokenWith({ sub: '1', sid: 's' });
    vi.stubGlobal('fetch', okFetch());
    const { GET } = await import('@/app/api/bff/chat/ws-token/route');
    const res = await GET();
    expect(res.status).toBe(200);
    const body = await res.json();
    expect(body).toEqual({ ok: true, data: { token: jar.access_token }, message: null });
  });

  it('ws-token은 access가 끝났으면 끝난 토큰을 주지 않고 다시 받게 한다', async () => {
    jar.refresh_session = `h.${Buffer.from('{"sub":"1"}').toString('base64url')}.s`;
    vi.stubGlobal('fetch', vi.fn(async () => beJson({ success: false, data: null, error: { message: '만료' } }, 401)));
    const { GET } = await import('@/app/api/bff/chat/ws-token/route');
    const res = await GET();
    expect(res.status).toBe(401);
    expect(await res.json()).toEqual({ ok: false, message: '로그인이 필요합니다.', reissueAs: '1' });
    expect(cookieStore.set).not.toHaveBeenCalled();
  });

  it('ws-token은 서버 장애면 그 상태를 알리고 토큰을 주지 않는다', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => { throw new TypeError('fetch failed'); }));
    const { GET } = await import('@/app/api/bff/chat/ws-token/route');
    const res = await GET();
    expect(res.status).toBe(502);
    expect(JSON.stringify(await res.json())).not.toContain('token');
  });

  it('ws-token은 쿠키 없으면 401', async () => {
    delete jar.access_token;
    const { GET } = await import('@/app/api/bff/chat/ws-token/route');
    const res = await GET();
    expect(res.status).toBe(401);
  });
});
