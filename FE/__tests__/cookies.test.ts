import { describe, it, expect, vi } from 'vitest';
import { ACCESS_COOKIE, REFRESH_COOKIE, setAuthCookies, clearAuthCookies, type CookieStore } from '@/lib/server/cookies';

function fakeStore(): CookieStore & { jar: Record<string, string> } {
  const jar: Record<string, string> = {};
  return {
    jar,
    set: vi.fn((name: string, value: string) => { jar[name] = value; }),
    delete: vi.fn((name: string) => { delete jar[name]; }),
    get: (name: string) => (name in jar ? { value: jar[name] } : undefined),
  };
}

describe('cookies', () => {
  it('access/refresh 쿠키를 httpOnly로 설정한다', () => {
    const store = fakeStore();
    setAuthCookies(store, { accessToken: 'A', refreshSession: 'R', refreshExpiresIn: 604800 });

    expect(store.jar[ACCESS_COOKIE]).toBe('A');
    expect(store.jar[REFRESH_COOKIE]).toBe('R');
    expect(store.delete).toHaveBeenCalledWith('refresh_token');
    const opts = (store.set as unknown as { mock: { calls: unknown[][] } }).mock.calls[0][2];
    expect(opts).toMatchObject({ httpOnly: true, sameSite: 'lax', path: '/', maxAge: 1800 });
    const refreshOpts = (store.set as unknown as { mock: { calls: unknown[][] } }).mock.calls[1][2];
    expect(refreshOpts).toMatchObject({ maxAge: 604800 });
  });

  it.each([null, { accessToken: 'A' }, { accessToken: 'A', refreshSession: 'R' }])('빠진 값이 있으면(%o) 쿠키를 건드리지 않는다', (tokens) => {
    const store = fakeStore();
    expect(setAuthCookies(store, tokens)).toBe(false);
    expect(store.set).not.toHaveBeenCalled();
  });

  it('두 쿠키를 모두 삭제한다', () => {
    const store = fakeStore();
    setAuthCookies(store, { accessToken: 'A', refreshSession: 'R', refreshExpiresIn: 604800 });
    clearAuthCookies(store);

    expect(store.jar[ACCESS_COOKIE]).toBeUndefined();
    expect(store.jar[REFRESH_COOKIE]).toBeUndefined();
    expect(store.delete).toHaveBeenCalledWith(ACCESS_COOKIE);
    expect(store.delete).toHaveBeenCalledWith(REFRESH_COOKIE);
    expect(store.delete).toHaveBeenCalledWith('refresh_token');
  });
});
