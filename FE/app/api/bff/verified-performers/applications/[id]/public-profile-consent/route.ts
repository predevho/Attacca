import { proxyAuthed } from '@/lib/server/bffProxy';
import type { IdParams } from '@/lib/server/routeParams';

/** 직접 지정된 회원이 화면에서 본 그 인증에 대해 프로필 공개에 동의한다. */
export async function POST(_request: Request, { params }: IdParams) {
  const { id } = await params;
  return proxyAuthed(`/api/v1/verified-performers/applications/${id}/public-profile-consent`, { method: 'POST' });
}
