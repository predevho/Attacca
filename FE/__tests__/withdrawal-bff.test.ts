// @vitest-environment node
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const { jar, store, beFetch, request } = vi.hoisted(() => {
  const jar: Record<string, string> = {};
  return {
    jar,
    beFetch: vi.fn(),
    request: { headers: new Headers() },
    store: {
      get: (name: string) => (name in jar ? { value: jar[name] } : undefined),
      set: vi.fn((name: string, value: string) => { jar[name] = value; }),
      delete: vi.fn((name: string) => { delete jar[name]; }),
    },
  };
});
vi.mock('next/headers', () => ({ cookies: async () => store, headers: async () => request.headers }));
vi.mock('@/lib/server/beClient', () => ({ beFetch }));

import { POST as login } from '@/app/api/bff/login/route';
import { POST as withdraw } from '@/app/api/bff/members/me/withdrawal/route';
import { POST as logout } from '@/app/api/bff/logout/route';
import { POST as cancel } from '@/app/api/bff/withdrawal/cancel/route';
import { POST as leave } from '@/app/api/bff/withdrawal/leave/route';
import { ticketIdOf } from '@/lib/server/ticketId';

const post = (body: unknown) => new Request('http://x', { method: 'POST', body: JSON.stringify(body) });
const ok = (data: unknown = null) => ({ ok: true, status: 200, data, message: null });
const fail = (status: number, code: string) => ({ ok: false, status, code, data: null, message: '안내' });
const TOKENS = { accessToken: 'A', refreshSession: 'R', refreshExpiresIn: 604800 };
const access = (sub: string) => `h.${Buffer.from(JSON.stringify({ sub, sid: 's' })).toString('base64url')}.s`;
const PENDING = JSON.stringify({ ticket: 'W', deadline: '2027-01-06T19:30:00' });

beforeEach(() => { vi.clearAllMocks(); beFetch.mockReset(); request.headers = new Headers(); });
afterEach(() => { for (const name of Object.keys(jar)) delete jar[name]; });

it('탈퇴를 신청한 회원이 로그인하면 티켓은 쿠키에만 두고 로그인시키지 않는다', async () => {
  beFetch.mockResolvedValue(ok({ withdrawalTicket: 'W', withdrawalDeadline: '2027-01-06T19:30:00' }));
  const res = await login(post({}));
  expect(await res.json()).toEqual({ ok: true, data: { withdrawal: true }, message: null });
  expect(jar).toEqual({ withdrawal_ticket: PENDING });
  expect(store.set).toHaveBeenCalledWith('withdrawal_ticket', PENDING, expect.objectContaining({ httpOnly: true, maxAge: 600 }));
});

describe('취소하지 않은 티켓', () => {
  it('나가면 지우고, 다른 탭이 새로 받은 티켓은 남긴다', async () => {
    jar.withdrawal_ticket = PENDING;
    await leave(post({ ticketId: ticketIdOf('other') }));
    expect(jar).toEqual({ withdrawal_ticket: PENDING });
    await leave(post({ ticketId: ticketIdOf('W') }));
    expect(jar).toEqual({});
    expect(beFetch).not.toHaveBeenCalled();
  });

  it('다른 계정으로 로그인하거나 로그아웃하면 지운다', async () => {
    jar.withdrawal_ticket = PENDING;
    beFetch.mockResolvedValue(ok(TOKENS));
    await login(post({}));
    expect(jar).toEqual({ access_token: 'A', refresh_session: 'R' });
    jar.withdrawal_ticket = PENDING;
    await logout();
    expect(jar).toEqual({});
  });
});

describe('탈퇴 신청', () => {
  it('되면 이 기기의 로그인 쿠키를 지우고, 안 되면 남긴다', async () => {
    jar.access_token = access('7');
    beFetch.mockResolvedValueOnce(fail(400, 'CURRENT_PASSWORD_MISMATCH')).mockResolvedValueOnce(ok());
    expect((await withdraw(post({ password: 'x' }))).status).toBe(400);
    expect(jar).toHaveProperty('access_token');
    expect((await withdraw(post({ password: 'pw' }))).status).toBe(200);
    expect(jar).toEqual({});
  });

  it('그 사이 다른 계정으로 로그인했으면 그 계정을 탈퇴시키지 않는다', async () => {
    jar.access_token = access('8');
    request.headers = new Headers({ 'x-attacca-account': '7' });
    expect((await withdraw(post({ password: 'pw' }))).status).toBe(409);
    expect(beFetch).not.toHaveBeenCalled();
    expect(jar).toHaveProperty('access_token');
  });
});

describe('탈퇴 취소', () => {
  it('쿠키의 티켓으로 취소하고 로그인한다', async () => {
    jar.withdrawal_ticket = PENDING;
    beFetch.mockResolvedValue(ok(TOKENS));
    const text = await (await cancel(post({ ticketId: ticketIdOf('W') }))).text();
    expect(JSON.parse(text)).toEqual({ ok: true, message: null });
    expect(JSON.parse(beFetch.mock.calls[0][1].body)).toEqual({ withdrawalTicket: 'W' });
    expect(jar).toEqual({ access_token: 'A', refresh_session: 'R' });
  });

  it.each([['다른 탭의 티켓', JSON.stringify({ ticket: 'other', deadline: 'x' })], ['깨진 값', '{'], ['없음', undefined]])('%s이면 서버를 부르지 않는다', async (_name, value) => {
    if (value) jar.withdrawal_ticket = value;
    expect((await (await cancel(post({ ticketId: ticketIdOf('W') }))).json()).data).toEqual({ restart: 'withdrawal_expired' });
    expect(beFetch).not.toHaveBeenCalled();
  });

  it.each([[401, 'WITHDRAWAL_TICKET_EXPIRED', 'withdrawal_expired'], [409, 'WITHDRAWAL_IN_PROGRESS', 'withdrawal_closed']])('%d %s이면 처음부터 하게 한다', async (status, code, restart) => {
    jar.withdrawal_ticket = PENDING;
    beFetch.mockResolvedValue(fail(status, code));
    expect((await (await cancel(post({ ticketId: ticketIdOf('W') }))).json()).data).toEqual({ restart });
  });

  it('서버 오류면 다시 해 볼 수 있게 티켓을 남긴다', async () => {
    jar.withdrawal_ticket = PENDING;
    beFetch.mockResolvedValue(fail(503, 'TOKEN_STORE_UNAVAILABLE'));
    expect((await cancel(post({ ticketId: ticketIdOf('W') }))).status).toBe(503);
    expect(jar).toEqual({ withdrawal_ticket: PENDING });
  });
});
