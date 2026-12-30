import { cookies } from 'next/headers';
import { authedBeFetch } from '@/lib/server/session';
import { clearAuthCookies, setAuthCookies, type IssuedTokens } from '@/lib/server/cookies';
import { userAgentHeader } from '@/lib/server/userAgent';
import { bffResultJson } from '@/lib/server/bffProxy';

/**
 * 비밀번호 변경. (DOMAIN-MEMBER-STATUTE §3.5)
 *
 * BE가 기존 로그인 세션을 모두 철회한 뒤, 현재 요청자에게만 새 세션을 발급한다.
 */
export async function PUT(request: Request) {
  const store = await cookies();
  const body = await request.text();
  const res = await authedBeFetch(store, '/api/members/me/password', {
    method: 'PUT', headers: userAgentHeader(request), body,
  });

  if (res.ok && !setAuthCookies(store, res.data as IssuedTokens | null)) {
    clearAuthCookies(store); // 앞 로그인은 BE가 이미 끝냈다
    return bffResultJson({ ...res, ok: false, status: 502, message: '비밀번호를 바꿨습니다. 새 비밀번호로 다시 로그인해 주세요.' });
  }
  return bffResultJson(res);
}
