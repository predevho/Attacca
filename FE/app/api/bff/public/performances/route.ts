import { proxyPublic } from '@/lib/server/bffProxy';

/** 공연 목록. 회원과 비회원이 함께 쓴다. ?scope=UPCOMING|PAST|SCHEDULED&from=&to=&cursor=&size= */
export async function GET(request: Request) {
  const search = new URL(request.url).search;
  return proxyPublic('/api/v1/public/performances' + search);
}
