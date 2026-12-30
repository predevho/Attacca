import { proxyAuthed } from '@/lib/server/bffProxy';

export async function POST(request: Request) {
  const body = await request.text();
  return proxyAuthed('/api/v1/verified-performers/applications', { method: 'POST', body });
}
