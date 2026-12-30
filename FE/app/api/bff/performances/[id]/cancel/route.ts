import { proxyAuthed } from '@/lib/server/bffProxy';
import type { IdParams } from '@/lib/server/routeParams';

/** 공연 취소. 주최자만 할 수 있고, 적은 사유는 공연을 보는 모두에게 보인다. */
export async function POST(request: Request, { params }: IdParams) {
  const { id } = await params;
  return proxyAuthed(`/api/v1/performances/${id}/cancel`, { method: 'POST', body: await request.text() });
}
