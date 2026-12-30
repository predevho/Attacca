import { proxyPublic } from '@/lib/server/bffProxy';

/** 공고 목록. 회원과 비회원이 함께 쓴다. ?scope=&instrument=&region=&payType=&cursor=&size= */
export async function GET(request: Request) {
  return proxyPublic('/api/v1/public/recruitments' + new URL(request.url).search);
}
