import { proxyAuthed } from '@/lib/server/bffProxy';
import type { IdParams } from '@/lib/server/routeParams';

export async function POST(_request: Request, { params }: IdParams) {
  const { id } = await params;
  return proxyAuthed(`/api/v1/verified-performers/applications/${encodeURIComponent(id)}/ownership-code`, { method: 'POST' });
}
