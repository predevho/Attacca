import { cookies } from 'next/headers';
import { redirect } from 'next/navigation';
import { authHref } from '@/lib/auth/authHref';
import { readLinkTicket } from '@/lib/server/oauthState';
import { ticketIdOf } from '@/lib/server/ticketId';
import { LinkForm } from './LinkForm';

/** 카카오와 이메일이 같은 회원이 있을 때, 비밀번호를 확인하고 두 로그인을 잇는 화면. */
export default async function LinkPage({ searchParams }: { searchParams: Promise<{ next?: string }> }) {
  const { next = null } = await searchParams;
  const ticket = readLinkTicket(await cookies());
  if (!ticket) redirect(authHref('/login', next, { error: 'oauth_link_expired' }));
  return <LinkForm next={next} ticketId={ticketIdOf(ticket)} />;
}
