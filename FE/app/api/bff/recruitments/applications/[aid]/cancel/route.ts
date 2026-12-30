import { proxyAuthed } from '@/lib/server/bffProxy';
import type { AidParams } from '@/lib/server/routeParams';

export async function POST(request: Request, { params }: AidParams) {
  const { aid } = await params;
  const body = await request.text(); // { reason }
  return proxyAuthed(`/api/v1/recruitments/applications/${aid}/cancel`, { method: 'POST', body });
}
