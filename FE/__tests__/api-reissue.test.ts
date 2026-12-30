import { describe, it, expect, vi, afterEach, beforeEach } from 'vitest';
import { getBff, peekBff, postBff } from '@/lib/api';

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status });
const EXPIRED = { ok: false, message: '로그인이 필요합니다.', reissueAs: '7' };
const SESSION = '/api/bff/session';

/** 브라우저의 Web Locks처럼 한 번에 하나씩 실행한다. */
function fakeLocks() {
  let last: Promise<unknown> = Promise.resolve();
  return {
    request: vi.fn((_name: string, run: () => Promise<unknown>) => {
      const mine = last.then(run);
      last = mine.catch(() => {});
      return mine;
    }),
  };
}

/** 주소마다 답을 정한다. 부른 순서를 남긴다. */
function stubFetch(answer: (path: string, nth: number) => Response | Promise<Response>) {
  const calls: string[] = [];
  const mock = vi.fn(async (path: string, _init?: RequestInit) => {
    calls.push(path);
    return answer(path, calls.filter((p) => p === path).length);
  });
  vi.stubGlobal('fetch', mock);
  return { calls, mock };
}

beforeEach(() => vi.stubGlobal('navigator', { locks: fakeLocks() }));
afterEach(() => vi.unstubAllGlobals());

describe('access가 끝났을 때', () => {
  it('다시 받아 원 요청을 그대로 한 번 더 보낸다', async () => {
    const { calls, mock } = stubFetch((path, nth) => path === SESSION ? json({ ok: true, data: { account: '7' }, message: null })
      : nth === 1 ? json(EXPIRED, 401) : json({ ok: true, data: { id: 1 }, message: null }));

    const res = await postBff('/api/bff/feed/posts', { content: '글' });

    expect(res).toEqual({ ok: true, data: { id: 1 }, message: null, status: 200 });
    expect(calls).toEqual(['/api/bff/feed/posts', SESSION, '/api/bff/feed/posts']);
    const [first, , second] = mock.mock.calls.map(([, init]) => init!);
    expect(second).toEqual({ ...first, headers: { ...first.headers, 'x-attacca-account': '7' } });
    expect(first.headers).not.toHaveProperty('x-attacca-account');
  });

  it('여러 요청이 함께 받아도 재발급은 한 번만 한다', async () => {
    const { calls } = stubFetch((path, nth) => path === SESSION ? json({ ok: true, data: { account: '7' }, message: null })
      : nth === 1 ? json(EXPIRED, 401) : json({ ok: true, data: path, message: null }));

    const results = await Promise.all(['/a', '/b', '/c'].map((path) => getBff(path)));

    expect(results.map((r) => r.data)).toEqual(['/a', '/b', '/c']);
    expect(calls.filter((path) => path === SESSION)).toHaveLength(1);
  });

  it('재발급이 끝난 뒤에 늦게 온 옛 토큰의 401로는 또 재발급하지 않는다', async () => {
    let answerSlow = (_res: Response) => {};
    const { calls } = stubFetch((path, nth) => path === SESSION ? json({ ok: true, data: { account: '7' }, message: null })
      : nth > 1 ? json({ ok: true, data: path, message: null })
      : path === '/slow' ? new Promise<Response>((resolve) => { answerSlow = resolve; }) : json(EXPIRED, 401));

    const slow = getBff('/slow');
    await getBff('/fast');
    answerSlow(json(EXPIRED, 401));

    expect((await slow).data).toBe('/slow');
    expect(calls.filter((path) => path === SESSION)).toHaveLength(1);
  });

  it('다시 보낸 요청도 401이면 되풀이하지 않는다', async () => {
    const { calls } = stubFetch((path) => path === SESSION
      ? json({ ok: true, data: { account: '7' }, message: null }) : json(EXPIRED, 401));

    const res = await getBff('/a');

    expect(res.status).toBe(401);
    expect(res).not.toHaveProperty('reissueAs');
    expect(calls).toHaveLength(3);
  });

  it.each([401, 503])('재발급이 %d이면 그 상태를 알리고 다시 보내지 않는다', async (status) => {
    const { calls } = stubFetch((path) => path === SESSION ? json({ ok: false, message: '안내' }, status) : json(EXPIRED, 401));

    expect(await getBff('/a')).toMatchObject({ ok: false, status, message: '안내' });
    expect(calls).toEqual(['/a', SESSION]);
  });

  it('그 사이 다른 계정으로 바뀌었으면 앞 회원이 쓴 것을 보내지 않는다', async () => {
    const { calls } = stubFetch((path) => path === SESSION
      ? json({ ok: true, data: { account: '8' }, message: null }) : json(EXPIRED, 401));

    const res = await postBff('/api/bff/feed/posts', { content: '7이 쓴 글' });

    expect(res).toMatchObject({ ok: false, status: 409 });
    expect(calls).toEqual(['/api/bff/feed/posts', SESSION]);
  });

  it('회원 번호를 붙여 보낸 요청은 쿠키가 다른 회원의 것이면 재발급하지도 보내지도 않는다', async () => {
    const { calls, mock } = stubFetch(() => json(EXPIRED, 401));

    expect(await postBff('/withdraw', {}, 8)).toMatchObject({ ok: false, status: 409 });
    expect(calls).toEqual(['/withdraw']);
    expect(mock.mock.calls[0][1]!.headers).toMatchObject({ 'x-attacca-account': '8' });
  });

  it('늦게 온 401 때문에 다시 보낼 때도 처음 보낸 회원을 알려, 그 사이 바뀐 계정으로 올라가지 않게 한다', async () => {
    let answerSlow = (_res: Response) => {};
    let loggedInAs = '7';
    const { calls, mock } = stubFetch((path, nth) => {
      if (path === SESSION) return json({ ok: true, data: { account: loggedInAs }, message: null });
      if (path === '/api/bff/login') { loggedInAs = '8'; return json({ ok: true, message: null }); }
      if (nth > 1) return json({ ok: false, message: '다른 계정' }, 409);
      return path === '/write' ? new Promise<Response>((resolve) => { answerSlow = resolve; }) : json(EXPIRED, 401);
    });

    const writing = postBff('/write', { content: '7이 쓴 글' });
    await getBff('/read'); // 7로 재발급이 끝난다
    await postBff('/api/bff/login', {}); // 8로 로그인한다
    answerSlow(json(EXPIRED, 401));

    expect((await writing).status).toBe(409);
    expect(calls.filter((path) => path === SESSION)).toHaveLength(1);
    expect(mock.mock.calls.at(-1)).toMatchObject(['/write', { headers: { 'x-attacca-account': '7' } }]);
  });

  it('로그인한 적이 없으면 재발급하지 않는다', async () => {
    const { calls } = stubFetch(() => json({ ok: false, message: '로그인이 필요합니다.' }, 401));
    expect((await getBff('/a')).status).toBe(401);
    expect(calls).toEqual(['/a']);
  });
});

describe('로그인 쿠키를 바꾸는 요청', () => {
  it('재발급이 끝나야 로그인을 보내므로 늦은 응답이 새 로그인을 덮어쓰지 못한다', async () => {
    let answerReissue = (_res: Response) => {};
    const { calls } = stubFetch((path) => path === SESSION ? new Promise<Response>((resolve) => { answerReissue = resolve; })
      : path === '/api/bff/login' ? json({ ok: true, message: null }) : json(EXPIRED, 401));

    const reading = getBff('/a');
    await vi.waitFor(() => expect(calls).toContain(SESSION));
    const login = postBff('/api/bff/login', {});
    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(calls).not.toContain('/api/bff/login');

    answerReissue(json({ ok: false, message: '다시 로그인' }, 401));
    await Promise.all([reading, login]);
    expect(calls).toEqual(['/a', SESSION, '/api/bff/login']);
  });

  it('비밀번호 변경처럼 차례를 쥔 요청이 401을 받아도 스스로를 기다리지 않는다', async () => {
    const path = '/api/bff/members/me/password';
    const { calls } = stubFetch((called, nth) => called === SESSION ? json({ ok: true, data: { account: '7' }, message: null })
      : nth === 1 ? json(EXPIRED, 401) : json({ ok: true, message: null }));

    expect((await postBff(path, {})).ok).toBe(true);
    expect(calls).toEqual([path, SESSION, path]);
  });

  it('화면을 옮겨도 응답을 끝까지 받는다', async () => {
    const { mock } = stubFetch(() => json({ ok: true, message: null }));
    await postBff('/api/bff/login', {});
    expect(mock.mock.calls[0][1]).toMatchObject({ keepalive: true });
  });

  it('Web Locks를 못 쓰는 브라우저에서도 보낸다', async () => {
    vi.stubGlobal('navigator', {});
    stubFetch(() => json({ ok: true, message: null }));
    expect((await postBff('/api/bff/login', {})).ok).toBe(true);
  });
});

describe('화면이 스스로 되풀이하는 확인', () => {
  it('access가 끝났어도 다시 받지 않고, 계정이 바뀌었으면 알린다', async () => {
    const { calls } = stubFetch(() => json(EXPIRED, 401));
    expect(await peekBff('/api/bff/notifications/unread-count', 7)).toBeNull();
    expect(await peekBff('/api/bff/notifications/unread-count', 8)).toMatchObject({ ok: false, status: 409 });
    expect(calls).not.toContain(SESSION);
  });

  it('로그인이 끝났으면 401을 그대로 준다', async () => {
    stubFetch(() => json({ ok: false, message: 'x' }, 401));
    expect(await peekBff('/api/bff/notifications/unread-count', 7)).toMatchObject({ ok: false, status: 401 });
  });
});
