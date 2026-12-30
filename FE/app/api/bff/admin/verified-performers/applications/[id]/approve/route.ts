import { proxyAuthed } from '@/lib/server/bffProxy';
import type { IdParams } from '@/lib/server/routeParams';

export async function POST(request: Request, { params }: IdParams) {
  const { id } = await params;
  return proxyAuthed(`/api/v1/admin/verified-performers/applications/${encodeURIComponent(id)}/approve`, { method: 'POST', body: await request.text() });
}
