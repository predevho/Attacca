import { cookies } from 'next/headers';
import { NextResponse } from 'next/server';
import { beFetch } from '@/lib/server/beClient';
import { loginResult } from '@/lib/server/loginResult';
import { clearLinkTicket, readLinkTicket } from '@/lib/server/oauthState';
import { ticketIdOf } from '@/lib/server/ticketId';
import { userAgentHeader } from '@/lib/server/userAgent';

/**
 * 비밀번호를 확인하고 카카오 계정을 기존 회원에 연결한 뒤 로그인시킨다.
 * 비밀번호가 틀리면 다시 해 볼 수 있게 티켓을 남기고, 더 이어 갈 수 없으면 `restart`로 알린다.
 */
export async function POST(request: Request) {
  const store = await cookies();
  const linkTicket = readLinkTicket(store);
  const restart = (error: string) => {
    clearLinkTicket(store);
    return NextResponse.json({ ok: true, data: { restart: error }, message: null });
  };
  const { password, ticketId } = (await request.json()) as { password?: string; ticketId?: string };
  if (!linkTicket) return restart('oauth_link_expired');
  // 다른 탭에서 다른 카카오 계정으로 다시 시작했다. 그 탭의 티켓은 남겨 둔다.
  if (ticketIdOf(linkTicket) !== ticketId) {
    return NextResponse.json({ ok: true, data: { restart: 'oauth_link_expired' }, message: null });
  }
  const res = await beFetch('/api/auth/oauth/link', {
    method: 'POST', headers: userAgentHeader(request), body: JSON.stringify({ linkTicket, password }),
  });
  if (res.code === 'OAUTH_LINK_EXPIRED') return restart('oauth_link_expired');
  if (res.code === 'OAUTH_LOGIN_CONFLICT') return restart('oauth');
  const response = loginResult(store, res);
  if (response.ok) clearLinkTicket(store);
  return response;
}
