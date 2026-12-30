import 'server-only';
import { NextResponse } from 'next/server';
import type { BeResult } from '@/lib/server/beClient';
import { bffResultJson } from '@/lib/server/bffProxy';
import { setAuthCookies, type CookieStore, type IssuedTokens } from '@/lib/server/cookies';
import { clearWithdrawalTicket, issueWithdrawalTicket } from '@/lib/server/withdrawalTicket';

type LoginData = IssuedTokens & { withdrawalTicket?: string | null; withdrawalDeadline?: string | null };

/**
 * 탈퇴를 신청한 회원이면 취소 티켓을 쿠키에 맡기고 true를 돌려준다. 이때는 로그인되지 않았다.
 * 아니면 앞서 로그인하다 만 회원의 티켓을 지운다.
 */
export function heldForWithdrawal(store: CookieStore, data: unknown): boolean {
  const { withdrawalTicket, withdrawalDeadline } = (data ?? {}) as LoginData;
  if (!withdrawalTicket || !withdrawalDeadline) {
    clearWithdrawalTicket(store);
    return false;
  }
  issueWithdrawalTicket(store, { ticket: withdrawalTicket, deadline: withdrawalDeadline });
  return true;
}

/** 로그인 결과로 쿠키를 심고 답한다. 탈퇴를 취소할지 물어야 하면 `withdrawal`을 붙인다. */
export function loginResult(store: CookieStore, res: BeResult): NextResponse {
  if (res.ok && heldForWithdrawal(store, res.data)) {
    return NextResponse.json({ ok: true, data: { withdrawal: true }, message: null });
  }
  if (res.ok && !setAuthCookies(store, res.data as IssuedTokens | null)) {
    return bffResultJson({ ...res, ok: false, status: 502, message: '서버 응답을 해석할 수 없습니다.' });
  }
  return bffResultJson(res);
}
