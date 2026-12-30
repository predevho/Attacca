import 'server-only';
import type { CookieStore } from '@/lib/server/cookies';

const COOKIE = 'withdrawal_ticket';
const MAX_AGE = 600; // BE가 준 티켓의 수명과 같다

/** 탈퇴를 취소할 수 있는 티켓과 기한. */
export type PendingWithdrawal = { ticket: string; deadline: string };

export function issueWithdrawalTicket(store: CookieStore, pending: PendingWithdrawal): void {
  store.set(COOKIE, JSON.stringify(pending), {
    httpOnly: true, sameSite: 'lax', secure: process.env.NODE_ENV === 'production', path: '/', maxAge: MAX_AGE,
  });
}

export function readWithdrawalTicket(store: Pick<CookieStore, 'get'>): PendingWithdrawal | null {
  try {
    const { ticket, deadline } = JSON.parse(store.get(COOKIE)?.value ?? '') as Partial<PendingWithdrawal>;
    return ticket && deadline ? { ticket, deadline } : null;
  } catch {
    return null;
  }
}

export function clearWithdrawalTicket(store: CookieStore): void {
  store.delete(COOKIE);
}
