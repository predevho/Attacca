import { proxyPublic } from '@/lib/server/bffProxy';
import type { IdParams } from '@/lib/server/routeParams';

/** 비회원이 보는 프로필. 공개에 동의한 인증 연주자만 나온다. */
export async function GET(_request: Request, { params }: IdParams) {
  const { id } = await params;
  return proxyPublic(`/api/public/members/${encodeURIComponent(id)}/profile`);
}
