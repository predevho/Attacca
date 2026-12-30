import 'server-only';
import type { CookieStore } from '@/lib/server/cookies';

export const STATE_COOKIE = 'oauth_state';
export const NEXT_COOKIE = 'oauth_next';
export const CODE_COOKIE = 'oauth_code';
export const LINK_COOKIE = 'oauth_link';
const STATE_MAX_AGE = 600; // 10분
const LINK_MAX_AGE = 600; // BE가 준 연결 티켓의 수명과 같다
const CODE_MAX_AGE = 60; // 콜백에서 바로 다음 화면이 쓴다

/** CSRF state를 생성해 httpOnly 쿠키에 저장하고 그 값을 반환한다. */
export function issueState(store: CookieStore): string {
  const state = crypto.randomUUID();
  store.set(STATE_COOKIE, state, {
    httpOnly: true,
    sameSite: 'lax',
    secure: process.env.NODE_ENV === 'production',
    path: '/',
    maxAge: STATE_MAX_AGE,
  });
  return state;
}

/** 쿠키의 state와 콜백 URL의 state가 정확히 일치하면 true. */
export function verifyState(store: CookieStore, urlState: string | null): boolean {
  const cookie = store.get(STATE_COOKIE)?.value;
  return !!cookie && !!urlState && cookie === urlState;
}

/** state 쿠키를 삭제한다(단일 사용). */
export function clearState(store: CookieStore): void {
  store.delete(STATE_COOKIE);
}

/** 목적지 없이 시작하면 앞서 남은 것을 지운다. 그대로 두면 엉뚱한 화면으로 간다. */
export function issueNext(store: CookieStore, next: string | null): void {
  if (!next) { store.delete(NEXT_COOKIE); return; }
  store.set(NEXT_COOKIE, next, { httpOnly: true, sameSite: 'lax', secure: process.env.NODE_ENV === 'production', path: '/', maxAge: 600 });
}

export function readNext(store: CookieStore): string | null {
  return store.get(NEXT_COOKIE)?.value ?? null;
}

export function clearNext(store: CookieStore): void {
  store.delete(NEXT_COOKIE);
}

/** 확인을 마친 인가 code를 잠깐 맡긴다. 주소에 남기지 않는다. */
export function issueCode(store: CookieStore, code: string): void {
  store.set(CODE_COOKIE, code, {
    httpOnly: true, sameSite: 'lax', secure: process.env.NODE_ENV === 'production', path: '/', maxAge: CODE_MAX_AGE,
  });
}

/** 비밀번호를 확인할 때까지 연결 티켓을 맡긴다. 화면의 스크립트는 읽지 못한다. */
export function issueLinkTicket(store: CookieStore, ticket: string): void {
  store.set(LINK_COOKIE, ticket, {
    httpOnly: true, sameSite: 'lax', secure: process.env.NODE_ENV === 'production', path: '/', maxAge: LINK_MAX_AGE,
  });
}

export function readLinkTicket(store: Pick<CookieStore, 'get'>): string | null {
  return store.get(LINK_COOKIE)?.value ?? null;
}

export function clearLinkTicket(store: CookieStore): void {
  store.delete(LINK_COOKIE);
}

/** 맡겨 둔 code를 꺼낸다. 한 번만 쓸 수 있다. */
export function takeCode(store: CookieStore): string | null {
  const code = store.get(CODE_COOKIE)?.value ?? null;
  store.delete(CODE_COOKIE);
  return code;
}
