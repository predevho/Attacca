import { beFetch } from '@/lib/server/beClient';
import { bffDataJson } from '@/lib/server/bffProxy';
import { clientIpHeaders } from '@/lib/server/clientIp';

/** 이메일로 확인 코드를 보낸다. */
export async function POST(request: Request) {
  return bffDataJson(await beFetch('/api/auth/email-codes', {
    method: 'POST', body: await request.text(), headers: clientIpHeaders(request),
  }));
}
