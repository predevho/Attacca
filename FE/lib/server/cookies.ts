import 'server-only';

export const ACCESS_COOKIE = 'access_token';
export const REFRESH_COOKIE = 'refresh_session';
const LEGACY_REFRESH_COOKIE = 'refresh_token';

const ACCESS_MAX_AGE = 1800;      // 30분(BE access 만료와 일치)

/** BE가 발급한 토큰. refresh는 바꾸지 않았으면 비어 있다. */
export type IssuedTokens = {
  accessToken?: string | null;
  refreshSession?: string | null;
  /** refresh가 끝날 때까지 남은 초. */
  refreshExpiresIn?: number | null;
};

/** next/headers의 cookies()가 반환하는 저장소의 최소 인터페이스(테스트를 위해 주입 가능하게 둔다). */
export type CookieStore = {
  set(name: string, value: string, options: Record<string, unknown>): void;
  delete(name: string): void;
  get(name: string): { value: string } | undefined;
};

function baseOptions(maxAge: number) {
  return {
    httpOnly: true,
    sameSite: 'lax' as const,
    secure: process.env.NODE_ENV === 'production',
    path: '/',
    maxAge,
  };
}

export function setAccessCookie(store: CookieStore, access: string): void {
  store.set(ACCESS_COOKIE, access, baseOptions(ACCESS_MAX_AGE));
}

/** 새 로그인의 쿠키를 심는다. 셋 중 하나라도 빠지거나 기간이 이상하면 아무것도 바꾸지 않고 false를 돌려준다. */
export function setAuthCookies(store: CookieStore, tokens: IssuedTokens | null): boolean {
  if (!tokens?.accessToken || !tokens.refreshSession) return false;
  const { refreshExpiresIn } = tokens;
  if (!Number.isInteger(refreshExpiresIn) || refreshExpiresIn! <= 0) return false;
  setAccessCookie(store, tokens.accessToken);
  store.set(REFRESH_COOKIE, tokens.refreshSession, baseOptions(refreshExpiresIn!));
  store.delete(LEGACY_REFRESH_COOKIE);
  return true;
}

export function clearAuthCookies(store: CookieStore): void {
  store.delete(ACCESS_COOKIE);
  store.delete(REFRESH_COOKIE);
  store.delete(LEGACY_REFRESH_COOKIE);
}
