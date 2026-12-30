import { proxyAuthed } from '@/lib/server/bffProxy';

export async function POST(request: Request) {
  return proxyAuthed('/api/v1/notifications/read-all', { method: 'POST', body: await request.text() });
}
