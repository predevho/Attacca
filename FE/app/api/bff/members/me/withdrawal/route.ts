import { cookies } from 'next/headers';
import { bffResultJson } from '@/lib/server/bffProxy';
import { clearAuthCookies } from '@/lib/server/cookies';
import { authedBeFetch } from '@/lib/server/session';

/** 탈퇴 신청. BE가 모든 기기를 로그아웃시키므로 이 기기의 쿠키도 지운다. */
export async function POST(request: Request) {
  const store = await cookies();
  const res = await authedBeFetch(store, '/api/members/me/withdrawal', {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: await request.text(),
  });
  if (res.ok) clearAuthCookies(store);
  return bffResultJson(res);
}
