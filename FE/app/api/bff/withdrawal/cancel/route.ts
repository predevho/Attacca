import { cookies } from 'next/headers';
import { NextResponse } from 'next/server';
import { beFetch } from '@/lib/server/beClient';
import { loginResult } from '@/lib/server/loginResult';
import { ticketIdOf } from '@/lib/server/ticketId';
import { userAgentHeader } from '@/lib/server/userAgent';
import { readWithdrawalTicket } from '@/lib/server/withdrawalTicket';

/** 탈퇴를 취소하고 로그인시킨다. 더 이어 갈 수 없으면 `restart`로 알린다. */
export async function POST(request: Request) {
  const store = await cookies();
  const restart = (error: string) => NextResponse.json({ ok: true, data: { restart: error }, message: null });
  const { ticketId } = (await request.json()) as { ticketId?: string };
  const pending = readWithdrawalTicket(store);
  // 다른 탭에서 다른 계정으로 로그인했을 수 있다. 화면에 보인 계정이 아니면 취소하지 않는다.
  if (!pending || ticketIdOf(pending.ticket) !== ticketId) return restart('withdrawal_expired');

  const res = await beFetch('/api/auth/withdrawal/cancel', {
    method: 'POST', headers: userAgentHeader(request), body: JSON.stringify({ withdrawalTicket: pending.ticket }),
  });
  if (res.code === 'WITHDRAWAL_TICKET_EXPIRED') return restart('withdrawal_expired');
  if (res.code === 'WITHDRAWAL_IN_PROGRESS') return restart('withdrawal_closed');
  return loginResult(store, res);
}
