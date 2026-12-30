import { proxyAuthed } from '@/lib/server/bffProxy';
import type { IdParams } from '@/lib/server/routeParams';

/** 화면에서 본 그 신청만 취소한다. */
export async function DELETE(_request: Request, { params }: IdParams) {
  const { id } = await params;
  return proxyAuthed(`/api/v1/members/me/nickname-change/${id}`, { method: 'DELETE' });
}
