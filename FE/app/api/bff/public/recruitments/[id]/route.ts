import { proxyPublic } from '@/lib/server/bffProxy';
import type { IdParams } from '@/lib/server/routeParams';

/** 비회원이 보는 공고 상세. 작성자의 회원 번호가 없어 프로필 링크와 관리 버튼은 나오지 않는다. */
export async function GET(_request: Request, { params }: IdParams) {
  const { id } = await params;
  return proxyPublic(`/api/v1/public/recruitments/${encodeURIComponent(id)}`);
}
