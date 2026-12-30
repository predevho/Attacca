import { proxyAuthed } from '@/lib/server/bffProxy';
import type { IdParams } from '@/lib/server/routeParams';

/** 올려 둔 파일을 공지 커버로 쓴다. */
export async function PUT(request: Request, { params }: IdParams) {
  const { id } = await params;
  return proxyAuthed(`/api/admin/notices/${encodeURIComponent(id)}/cover`, { method: 'PUT', body: await request.text() });
}
