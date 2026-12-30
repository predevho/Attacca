import { proxyAuthed } from '@/lib/server/bffProxy';

/** 비밀번호가 없는 회원에게 탈퇴 확인 코드를 메일로 보낸다. */
export async function POST() {
  return proxyAuthed('/api/members/me/withdrawal/code', { method: 'POST' });
}
