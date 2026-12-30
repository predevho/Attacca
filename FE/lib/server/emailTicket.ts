import 'server-only';
import { NextResponse } from 'next/server';
import type { BeResult } from '@/lib/server/beClient';
import { bffResultJson } from '@/lib/server/bffProxy';
import type { CookieStore } from '@/lib/server/cookies';
import type { EmailPurpose } from '@/lib/auth/emailPurpose';
import { ticketIdOf } from '@/lib/server/ticketId';

const COOKIE: Record<EmailPurpose, string> = { SIGNUP: 'email_ticket_signup', PASSWORD_RESET: 'email_ticket_reset' };

export function isEmailPurpose(value: unknown): value is EmailPurpose {
  return typeof value === 'string' && Object.hasOwn(COOKIE, value);
}

/** 이메일을 확인했다는 증표를 맡긴다. 화면에는 증표를 가리키는 값만 돌려준다. */
export function issueEmailTicket(store: CookieStore, purpose: EmailPurpose, ticket: string, maxAge: number): string {
  store.set(COOKIE[purpose], ticket, {
    httpOnly: true, sameSite: 'lax', secure: process.env.NODE_ENV === 'production', path: '/', maxAge,
  });
  return ticketIdOf(ticket);
}

/** 화면이 확인한 바로 그 증표를 꺼낸다. 다른 탭에서 다른 이메일을 확인했으면 없는 것으로 본다. */
export function readEmailTicket(store: CookieStore, purpose: EmailPurpose, ticketId: unknown): string | null {
  const ticket = store.get(COOKIE[purpose])?.value;
  return ticket && ticketIdOf(ticket) === ticketId ? ticket : null;
}

/**
 * 증표를 쓴 결과로 답한다. 다시 확인해야 하면 `restart`를 붙인다.
 *
 * 성공해도 쿠키는 지우지 않는다. 쓴 증표는 서버가 이미 버렸고, 답을 기다리는 사이 다른 탭이 새 증표를
 * 맡겼으면 그것을 지우게 된다.
 */
export function emailTicketResult(res: BeResult | null): NextResponse {
  if (!res || res.code === 'EMAIL_TICKET_EXPIRED') {
    return NextResponse.json({
      ok: false, data: { restart: true }, message: '이메일 확인을 이어 갈 수 없습니다. 이메일부터 다시 확인해 주세요.',
    }, { status: 400 });
  }
  return bffResultJson(res);
}
