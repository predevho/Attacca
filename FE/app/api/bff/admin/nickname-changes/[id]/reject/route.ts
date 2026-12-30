import { proxyAuthed } from '@/lib/server/bffProxy';
import type { IdParams } from '@/lib/server/routeParams';

export async function POST(request: Request, { params }: IdParams) {
  const { id } = await params;
  return proxyAuthed(`/api/v1/admin/nickname-changes/${id}/reject`, { method: 'POST', body: await request.text() });
}
