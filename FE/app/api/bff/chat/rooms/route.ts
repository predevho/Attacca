import { proxyAuthed } from '@/lib/server/bffProxy';

export async function GET(request: Request) {
  const search = new URL(request.url).search; // ?page=&size=
  return proxyAuthed('/api/v1/chat/rooms' + search);
}

export async function POST(request: Request) {
  const body = await request.text();
  return proxyAuthed('/api/v1/chat/rooms', { method: 'POST', body });
}
