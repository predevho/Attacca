import { proxyAuthed } from '@/lib/server/bffProxy';
import type { IdParams } from '@/lib/server/routeParams';

export async function GET(request: Request, { params }: IdParams) {
  const { id } = await params;
  const search = new URL(request.url).search; // ?cursor=&size= 또는 ?after=&size=
  return proxyAuthed(`/api/v1/chat/rooms/${id}/messages` + search);
}

export async function POST(request: Request, { params }: IdParams) {
  const { id } = await params;
  const body = await request.text();
  return proxyAuthed(`/api/v1/chat/rooms/${id}/messages`, { method: 'POST', body });
}
