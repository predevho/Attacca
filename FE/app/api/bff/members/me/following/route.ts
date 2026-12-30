import { proxyAuthed } from '@/lib/server/bffProxy';

export async function GET(request: Request) {
  const search = new URL(request.url).search; // ?cursor=&size=
  return proxyAuthed('/api/v1/members/me/following' + search);
}
