import { cookies } from 'next/headers';
import { beFetch } from '@/lib/server/beClient';
import { emailTicketResult, readEmailTicket } from '@/lib/server/emailTicket';

/** 확인을 마친 이메일로 가입한다. */
export async function POST(request: Request) {
  const { ticketId, ...form } = (await request.json()) as Record<string, unknown>;
  const emailTicket = readEmailTicket(await cookies(), 'SIGNUP', ticketId);
  const res = emailTicket
    ? await beFetch('/api/auth/signup', { method: 'POST', body: JSON.stringify({ ...form, emailTicket }) }) : null;
  return emailTicketResult(res);
}
