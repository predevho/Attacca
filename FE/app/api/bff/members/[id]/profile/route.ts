import { proxyAuthed } from '@/lib/server/bffProxy';
import type { IdParams } from '@/lib/server/routeParams';

/** 로그인한 회원이 보는 다른 회원의 프로필. */
export async function GET(_request: Request, { params }: IdParams) {
  const { id } = await params;
  return proxyAuthed(`/api/members/${encodeURIComponent(id)}/profile`);
}
