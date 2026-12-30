import { cookies } from 'next/headers';
import { NextResponse } from 'next/server';
import { authHref } from '@/lib/auth/authHref';
import { safeNext } from '@/lib/home/logic';
import { clearAuthCookies, setAccessCookie, setAuthCookies, type IssuedTokens } from '@/lib/server/cookies';
import { exchangeCode } from '@/lib/server/kakao';
import { heldForWithdrawal } from '@/lib/server/loginResult';
import { clearLinkTicket, clearNext, issueLinkTicket, readNext, takeCode } from '@/lib/server/oauthState';
import { userAgentHeader } from '@/lib/server/userAgent';

/** 로그인 화면이 이유를 따로 알리는 실패. */
const FAILURES: Record<string, string> = { OAUTH_LINK_REQUIRED: 'oauth_link', WITHDRAWAL_IN_PROGRESS: 'withdrawal_closed' };

/**
 * 카카오 로그인을 마친다. 콜백이 맡겨 둔 code로 로그인하고 갈 곳을 알려 준다.
 * 화면이 부르므로 다른 탭의 재발급·로그아웃과 차례를 지킬 수 있다.
 */
export async function POST(request: Request) {
  const store = await cookies();
  const next = readNext(store);
  clearNext(store);
  clearLinkTicket(store); // 앞서 하다 만 연결
  const code = takeCode(store);
  const go = (to: string) => NextResponse.json({ ok: true, data: { to }, message: null });
  if (!code) return go(authHref('/login', next, { error: 'oauth' }));

  const res = await exchangeCode(code, process.env.KAKAO_REDIRECT_URI ?? '', userAgentHeader(request));
  if (!res.ok) {
    return go(authHref('/login', next, { error: FAILURES[res.code ?? ''] ?? 'oauth' }));
  }

  if (heldForWithdrawal(store, res.data)) return go(authHref('/login/withdrawal', next));
  const tokens = res.data as IssuedTokens & { isNewMember?: boolean; onboardingTicket?: string | null; linkTicket?: string | null };
  if (tokens.linkTicket) {
    issueLinkTicket(store, tokens.linkTicket);
    return go(authHref('/login/link', next));
  }
  if (tokens.isNewMember && tokens.onboardingTicket) {
    // 앞서 로그인한 계정의 refresh가 남으면 가입권이 끝난 뒤 그 계정으로 되돌아간다.
    clearAuthCookies(store);
    setAccessCookie(store, tokens.onboardingTicket);
    return go(authHref('/signup/nickname', next));
  }
  if (!setAuthCookies(store, tokens)) return go(authHref('/login', next, { error: 'oauth' }));
  return go(safeNext(next));
}
