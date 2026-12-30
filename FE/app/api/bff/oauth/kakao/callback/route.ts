import { cookies } from 'next/headers';
import { authHref } from '@/lib/auth/authHref';
import { clearNext, clearState, issueCode, readNext, verifyState } from '@/lib/server/oauthState';
import { redirectTo } from '@/lib/server/redirect';

/**
 * 카카오에서 돌아오는 곳. 요청을 확인하고 code를 맡긴 뒤 로그인을 마칠 화면으로 보낸다.
 * 여기서 바로 로그인 쿠키를 심으면 다른 탭에서 늦게 온 재발급 응답이 덮어쓸 수 있다.
 */
export async function GET(request: Request) {
  const url = new URL(request.url);
  const store = await cookies();
  const code = url.searchParams.get('code');
  const cancelled = url.searchParams.has('error');
  const next = readNext(store);

  // 맞지 않는 state는 다른 탭에서 새로 시작한 로그인의 것이므로 남겨 둔다.
  const stateOk = verifyState(store, url.searchParams.get('state'));
  if (stateOk) clearState(store);
  if (stateOk && code && !cancelled) {
    issueCode(store, code);
    return redirectTo('/login/kakao');
  }

  if (stateOk) clearNext(store);
  return redirectTo(authHref('/login', next, { error: cancelled ? 'kakao_cancelled' : stateOk ? 'oauth' : 'state' }));
}
