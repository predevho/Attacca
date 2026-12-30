import { cookies } from 'next/headers';
import { authedBeFetch } from '@/lib/server/session';
import { clearAuthCookies, setAuthCookies, type IssuedTokens } from '@/lib/server/cookies';
import { userAgentHeader } from '@/lib/server/userAgent';
import { bffResultJson } from '@/lib/server/bffProxy';

export async function PATCH(request: Request) {
  const body = await request.text();
  const store = await cookies();
  const res = await authedBeFetch(store, '/api/members/me', {
    method: 'PATCH',
    headers: { 'content-type': 'application/json' },
    body,
  });
  return bffResultJson(res);
}

export async function POST(request: Request) {
  const body = await request.text();
  const store = await cookies();
  const res = await authedBeFetch(store, '/api/members/me/onboarding', {
    method: 'POST',
    headers: { 'content-type': 'application/json', ...userAgentHeader(request) },
    body,
  });
  if (res.ok && !setAuthCookies(store, res.data as IssuedTokens | null)) {
    clearAuthCookies(store); // 가입권은 한 번 쓰면 끝난다
    return bffResultJson({ ...res, ok: false, status: 502, message: '가입을 마쳤습니다. 카카오로 다시 로그인해 주세요.' });
  }
  return bffResultJson(res);
}
