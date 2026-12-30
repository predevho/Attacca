import { cookies } from 'next/headers';
import { redirect } from 'next/navigation';
import { authHref } from '@/lib/auth/authHref';
import { formatDateTime } from '@/lib/home/logic';
import { ticketIdOf } from '@/lib/server/ticketId';
import { readWithdrawalTicket } from '@/lib/server/withdrawalTicket';
import { WithdrawalCancelForm } from './WithdrawalCancelForm';

/** 탈퇴를 신청한 회원이 로그인했을 때, 취소할지 묻는 화면. */
export default async function WithdrawalPage({ searchParams }: { searchParams: Promise<{ next?: string }> }) {
  const { next = null } = await searchParams;
  const pending = readWithdrawalTicket(await cookies());
  if (!pending) redirect(authHref('/login', next, { error: 'withdrawal_expired' }));
  return <WithdrawalCancelForm next={next} ticketId={ticketIdOf(pending.ticket)} deadline={formatDateTime(pending.deadline)} />;
}
