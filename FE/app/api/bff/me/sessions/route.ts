import { cookies } from 'next/headers';
import { bffResultJson, proxyAuthed } from '@/lib/server/bffProxy';
import { clearAuthCookies } from '@/lib/server/cookies';
import { authedBeFetch } from '@/lib/server/session';

const PATH = '/api/members/me/sessions';

/** 로그인한 기기 목록. */
export async function GET() {
  return proxyAuthed(PATH);
}

/** 모든 기기에서 로그아웃한다. 이 기기도 끝나므로 쿠키를 지운다. */
export async function DELETE() {
  const store = await cookies();
  const res = await authedBeFetch(store, PATH, { method: 'DELETE' });
  if (res.ok) clearAuthCookies(store);
  return bffResultJson(res);
}
