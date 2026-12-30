import { proxyAuthed } from '@/lib/server/bffProxy';

export async function GET(request: Request) {
  return proxyAuthed('/api/v1/admin/reports/hidden' + new URL(request.url).search); // ?cursor=&size=
}
