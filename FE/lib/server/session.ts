import 'server-only';
import { headers } from 'next/headers';
import { ACCOUNT_HEADER } from '@/lib/auth/accountHeader';
import { beFetch, type BeResult } from '@/lib/server/beClient';
import {
  ACCESS_COOKIE, REFRESH_COOKIE,
  setAccessCookie, setAuthCookies, clearAuthCookies, type CookieStore, type IssuedTokens,
} from '@/lib/server/cookies';

const UNAUTHENTICATED: BeResult = { ok: false, status: 401, data: null, message: '로그인이 필요합니다.' };

const INVALID_REISSUE_RESPONSE: BeResult = {
  ok: false, status: 502, data: null, message: '서버 응답을 해석할 수 없습니다.',
};

const ACCOUNT_CHANGED: BeResult = {
  ok: false, status: 409, data: null, message: '다른 계정으로 로그인했습니다. 화면을 새로고침해 주세요.',
};

/** 토큰에 적힌 값. 서명을 확인하지 않으므로 이것으로 무엇을 허용하면 안 된다. 권한은 BE가 판단한다. */
function claimOf(token: string, name: 'sub' | 'sid'): string {
  try {
    const value = JSON.parse(Buffer.from(token.split('.')[1], 'base64url').toString())[name];
    return typeof value === 'string' ? value : '';
  } catch {
    return '';
  }
}

/** 토큰의 회원 번호. 다른 계정으로 바뀌었는지 비교할 때만 쓴다. */
const accountOf = (token: string) => claimOf(token, 'sub');

/** 소셜 가입을 마치지 않은 사람의 임시 토큰인지. 로그인 세션 번호가 없다. */
export const isOnboardingTicket = (token: string) => claimOf(token, 'sid') === '';

/**
 * 인증이 필요한 BE 호출. **쿠키를 바꾸지 않는다.**
 *
 * access가 끝났고 다시 받을 수 있으면 `reissueAs`를 붙여 401로 답한다. 브라우저가 재발급을 따로 요청하고
 * 원 요청을 다시 보낸다. 여기서 재발급하면 늦게 도착한 응답이, 그 사이 다른 탭에서 새로 로그인한 쿠키를 덮어쓴다.
 *
 * 다시 보낸 요청에는 처음 보낸 회원 번호가 붙어 온다. 그 사이 쿠키가 다른 회원의 것으로 바뀌었으면
 * BE에 보내지 않는다. 보내면 앞 회원이 쓴 것이 새 회원의 이름으로 올라간다.
 */
export async function authedBeFetch(store: Pick<CookieStore, 'get'>, path: string, init?: RequestInit): Promise<BeResult> {
  const access = store.get(ACCESS_COOKIE)?.value;
  if (access) {
    const sentBy = (await headers()).get(ACCOUNT_HEADER);
    if (sentBy !== null && sentBy !== accountOf(access)) return ACCOUNT_CHANGED;
    const res = await beFetch(path, {
      ...init, headers: { ...(init?.headers ?? {}), Authorization: `Bearer ${access}` },
    });
    if (res.status !== 401) return res;
  }
  const refreshSession = store.get(REFRESH_COOKIE)?.value;
  return refreshSession ? { ...UNAUTHENTICATED, reissueAs: accountOf(refreshSession) } : UNAUTHENTICATED;
}

/**
 * 로그인 세션으로 토큰을 다시 받아 쿠키에 심는다. 브라우저가 로그인·로그아웃과 겹치지 않게 부른다.
 *
 * 쿠키는 BE가 401로 답했을 때만 지운다. 연결 실패나 5xx는 로그인이 끝났다는 뜻이 아니므로 남긴다.
 * 성공하면 `data.account`로 어느 회원의 토큰인지 알린다.
 */
export async function reissue(store: CookieStore): Promise<BeResult> {
  const refreshSession = store.get(REFRESH_COOKIE)?.value;
  if (!refreshSession) {
    clearAuthCookies(store);
    return UNAUTHENTICATED;
  }
  const res = await beFetch('/api/auth/reissue', { method: 'POST', body: JSON.stringify({ refreshSession }) });
  if (res.status === 401) {
    clearAuthCookies(store);
    return UNAUTHENTICATED;
  }
  if (!res.ok) return { ...res, data: null };

  const tokens = res.data as IssuedTokens | null;
  // 방금 바뀐 토큰을 다시 냈으면 access만 온다. 새 refresh는 먼저 온 응답에 있으므로 쿠키를 그대로 둔다.
  if (tokens?.accessToken && tokens.refreshSession == null && tokens.refreshExpiresIn == null) {
    setAccessCookie(store, tokens.accessToken);
  } else if (!setAuthCookies(store, tokens)) {
    return INVALID_REISSUE_RESPONSE;
  }
  return { ok: true, status: 200, data: { account: accountOf(refreshSession) }, message: null };
}
