import { proxyAuthed } from '@/lib/server/bffProxy';

export async function GET() {
  return proxyAuthed('/api/v1/chat/requests/count');
}
