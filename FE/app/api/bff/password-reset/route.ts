import { cookies } from 'next/headers';
import { beFetch } from '@/lib/server/beClient';
import { emailTicketResult, readEmailTicket } from '@/lib/server/emailTicket';

/** 확인을 마친 이메일의 비밀번호를 새로 정한다. */
export async function POST(request: Request) {
  const { ticketId, newPassword } = (await request.json()) as Record<string, unknown>;
  const emailTicket = readEmailTicket(await cookies(), 'PASSWORD_RESET', ticketId);
  const res = emailTicket
    ? await beFetch('/api/auth/password-reset', { method: 'POST', body: JSON.stringify({ emailTicket, newPassword }) }) : null;
  return emailTicketResult(res);
}
