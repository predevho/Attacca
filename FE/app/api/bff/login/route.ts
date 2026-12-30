import { cookies } from 'next/headers';
import { beFetch } from '@/lib/server/beClient';
import { loginResult } from '@/lib/server/loginResult';
import { userAgentHeader } from '@/lib/server/userAgent';

export async function POST(request: Request) {
  const body = await request.text();
  const res = await beFetch('/api/auth/login', { method: 'POST', headers: userAgentHeader(request), body });
  return loginResult(await cookies(), res);
}
