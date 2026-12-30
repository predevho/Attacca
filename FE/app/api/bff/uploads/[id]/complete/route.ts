import { proxyAuthed } from '@/lib/server/bffProxy';
import type { IdParams } from '@/lib/server/routeParams';

/** 다 올렸다고 알린다. 서버가 실제 파일을 확인해야 글에 붙일 수 있다. */
export async function POST(_request: Request, { params }: IdParams) {
  const { id } = await params;
  return proxyAuthed(`/api/v1/uploads/${encodeURIComponent(id)}/complete`, { method: 'POST' });
}
