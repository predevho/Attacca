import { cookies } from 'next/headers';
import { NextResponse } from 'next/server';
import { bffResultJson } from '@/lib/server/bffProxy';
import { ACCESS_COOKIE } from '@/lib/server/cookies';
import { authedBeFetch, isOnboardingTicket } from '@/lib/server/session';

/**
 * STOMP CONNECT용 토큰 발급. httpOnly access 쿠키를 서버측에서 읽어 클라이언트에 반환한다.
 * 토큰이 WS 연결 동안 JS에 노출되는 트레이드오프를 감수한다.
 *
 * 쿠키의 access가 이미 끝났을 수 있으므로 먼저 신원을 확인한다. 끝났으면 브라우저가 재발급한 뒤 다시 부른다.
 * 그러지 않으면 30분 넘게 켜 둔 채팅이 끊긴 뒤 다시 붙지 못한다.
 */
export async function GET() {
  const store = await cookies();
  const identity = await authedBeFetch(store, '/api/members/me');
  const token = store.get(ACCESS_COOKIE)?.value;
  if (!identity.ok || !token) return bffResultJson({ ...identity, ok: false });
  // 가입을 마치지 않은 사람도 신원 조회는 된다. 채팅 서버는 거절하므로 그대로 주면 끝없이 다시 연결한다.
  if (isOnboardingTicket(token)) {
    return bffResultJson({ ok: false, status: 401, data: null, message: '가입을 마친 뒤 이용할 수 있습니다.' });
  }
  return NextResponse.json({ ok: true, data: { token }, message: null });
}
