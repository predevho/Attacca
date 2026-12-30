import { cookies } from 'next/headers';
import { NextResponse } from 'next/server';
import { ticketIdOf } from '@/lib/server/ticketId';
import { clearWithdrawalTicket, readWithdrawalTicket } from '@/lib/server/withdrawalTicket';

/** 탈퇴를 취소하지 않고 나간다. 티켓이 남으면 같은 브라우저를 쓰는 다른 사람이 비밀번호 없이 취소하고 로그인할 수 있다. */
export async function POST(request: Request) {
  const store = await cookies();
  const { ticketId } = (await request.json()) as { ticketId?: string };
  const pending = readWithdrawalTicket(store);
  // 다른 탭에서 새로 받은 티켓은 그 탭이 쓴다.
  if (pending && ticketIdOf(pending.ticket) === ticketId) clearWithdrawalTicket(store);
  return NextResponse.json({ ok: true, data: null, message: null });
}
