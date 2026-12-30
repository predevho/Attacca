import { proxyAuthed } from '@/lib/server/bffProxy';

export async function POST(request: Request) {
  return proxyAuthed('/api/v1/reports', { method: 'POST', body: await request.text() });
}
