// @vitest-environment node
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const { jar, store, beFetch } = vi.hoisted(() => {
  const jar: Record<string, string> = {};
  return {
    jar,
    beFetch: vi.fn(),
    store: {
      get: (name: string) => (name in jar ? { value: jar[name] } : undefined),
      set: vi.fn((name: string, value: string) => { jar[name] = value; }),
      delete: vi.fn((name: string) => { delete jar[name]; }),
    },
  };
});
vi.mock('next/headers', () => ({ cookies: async () => store, headers: async () => new Headers() }));
vi.mock('@/lib/server/beClient', () => ({ beFetch }));

import { POST as reset } from '@/app/api/bff/password-reset/route';
import { POST as signup } from '@/app/api/bff/signup/route';
import { POST as verify } from '@/app/api/bff/email-codes/verify/route';
import { ticketIdOf } from '@/lib/server/ticketId';

const post = (body: unknown) => new Request('http://x', { method: 'POST', body: JSON.stringify(body) });
const ok = { ok: true, status: 200, data: null, message: null };

beforeEach(() => { vi.clearAllMocks(); beFetch.mockReset(); });
afterEach(() => { for (const name of Object.keys(jar)) delete jar[name]; });

describe('이메일을 확인한 증표', () => {
  it.each([['SIGNUP', 'email_ticket_signup'], ['PASSWORD_RESET', 'email_ticket_reset']])('%s 증표는 쿠키에만 두고 화면에는 가리키는 값만 준다', async (purpose, cookie) => {
    beFetch.mockResolvedValue({ ...ok, data: { emailTicket: 'secret', expiresIn: 1800 } });
    const res = await verify(post({ email: 'a@b.co', purpose, code: '123456' }));
    const text = await res.text();
    expect(text).not.toContain('secret');
    expect(JSON.parse(text).data).toEqual({ ticketId: ticketIdOf('secret') });
    expect(store.set).toHaveBeenCalledWith(cookie, 'secret', expect.objectContaining({ httpOnly: true, sameSite: 'lax', maxAge: 1800 }));
  });

  it('코드가 틀리면 쿠키를 만들지 않는다', async () => {
    beFetch.mockResolvedValue({ ok: false, status: 400, data: null, message: '코드가 틀렸습니다.' });
    expect((await verify(post({ purpose: 'SIGNUP' }))).status).toBe(400);
    expect(store.set).not.toHaveBeenCalled();
  });

  it.each(['OTHER', 'toString', undefined])('모르는 용도(%s)는 서버를 부르지 않는다', async (purpose) => {
    expect((await verify(post({ purpose }))).status).toBe(400);
    expect(beFetch).not.toHaveBeenCalled();
  });
});

describe.each([
  { name: '가입', route: signup, cookie: 'email_ticket_signup', path: '/api/auth/signup', form: { loginId: 'user_0001' } },
  { name: '재설정', route: reset, cookie: 'email_ticket_reset', path: '/api/auth/password-reset', form: { newPassword: 'newpass123' } },
])('$name', ({ route, cookie, path, form }) => {
  it('쿠키의 증표를 붙여 보낸다', async () => {
    jar[cookie] = 'secret';
    beFetch.mockResolvedValue(ok);
    expect((await route(post({ ...form, ticketId: ticketIdOf('secret') }))).status).toBe(200);
    expect(beFetch.mock.calls[0][0]).toBe(path);
    expect(JSON.parse(beFetch.mock.calls[0][1].body)).toEqual({ ...form, emailTicket: 'secret' });
  });

  it('답을 기다리는 사이 다른 탭이 맡긴 증표는 성공해도 남는다', async () => {
    jar[cookie] = 'secret';
    beFetch.mockImplementation(async () => { jar[cookie] = 'other'; return ok; });
    expect((await route(post({ ...form, ticketId: ticketIdOf('secret') }))).status).toBe(200);
    expect(jar).toEqual({ [cookie]: 'other' });
  });

  it('다른 탭에서 다른 이메일을 확인했으면 보내지 않고, 그 증표는 남긴다', async () => {
    jar[cookie] = 'other';
    const res = await route(post({ ...form, ticketId: ticketIdOf('secret') }));
    expect((await res.json()).data).toEqual({ restart: true });
    expect(beFetch).not.toHaveBeenCalled();
    expect(jar).toEqual({ [cookie]: 'other' });
  });

  it('화면이 증표를 가리키지 않으면 보내지 않는다', async () => {
    jar[cookie] = 'secret';
    expect((await (await route(post(form))).json()).data).toEqual({ restart: true });
    expect(beFetch).not.toHaveBeenCalled();
  });

  it('증표가 만료됐으면 처음부터 하라고 알린다', async () => {
    jar[cookie] = 'secret';
    beFetch.mockResolvedValue({ ok: false, status: 400, code: 'EMAIL_TICKET_EXPIRED', data: null, message: '만료' });
    expect((await (await route(post({ ...form, ticketId: ticketIdOf('secret') }))).json()).data).toEqual({ restart: true });
  });

  it('다른 이유로 거절되면 증표를 남겨 고쳐서 다시 낼 수 있다', async () => {
    jar[cookie] = 'secret';
    beFetch.mockResolvedValue({ ok: false, status: 409, code: 'X', data: null, message: '이미 있습니다.' });
    const res = await route(post({ ...form, ticketId: ticketIdOf('secret') }));
    expect(res.status).toBe(409);
    expect((await res.json()).message).toBe('이미 있습니다.');
    expect(jar).toEqual({ [cookie]: 'secret' });
  });
});
