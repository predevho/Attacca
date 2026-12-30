import { proxyAuthed } from '@/lib/server/bffProxy';

const PATH = '/api/v1/members/me/nickname-change';

/** 내 최근 닉네임 변경 신청. 신청한 적이 없으면 data가 null이다. */
export async function GET() {
  return proxyAuthed(PATH);
}

export async function POST(request: Request) {
  return proxyAuthed(PATH, { method: 'POST', body: await request.text() });
}
