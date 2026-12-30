import { cookies } from 'next/headers';
import { NextResponse } from 'next/server';
import { beFetch } from '@/lib/server/beClient';
import { bffResultJson } from '@/lib/server/bffProxy';
import { isEmailPurpose, issueEmailTicket } from '@/lib/server/emailTicket';

/** 코드를 확인하고 증표를 쿠키에 맡긴다. */
export async function POST(request: Request) {
  const body = (await request.json()) as { email?: string; purpose?: string; code?: string };
  const { purpose } = body;
  if (!isEmailPurpose(purpose)) {
    return bffResultJson({ ok: false, status: 400, data: null, message: '올바르지 않은 요청입니다.' });
  }
  const res = await beFetch('/api/auth/email-codes/verify', { method: 'POST', body: JSON.stringify(body) });
  if (!res.ok) return bffResultJson(res);

  const { emailTicket, expiresIn } = (res.data ?? {}) as { emailTicket?: string; expiresIn?: number };
  if (!emailTicket || !Number.isInteger(expiresIn)) {
    return bffResultJson({ ok: false, status: 502, data: null, message: '서버 응답을 해석할 수 없습니다.' });
  }
  const ticketId = issueEmailTicket(await cookies(), purpose, emailTicket, expiresIn!);
  return NextResponse.json({ ok: true, data: { ticketId }, message: null });
}
