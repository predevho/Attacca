import { proxyAuthed } from '@/lib/server/bffProxy';

export async function GET(request: Request) {
  return proxyAuthed('/api/v1/admin/nickname-changes' + new URL(request.url).search); // ?status=&page=&size=
}
