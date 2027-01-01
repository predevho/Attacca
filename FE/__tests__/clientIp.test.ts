import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { POST } from '@/app/api/bff/email-codes/route';
import { clientIpHeaders } from '@/lib/server/clientIp';

vi.mock('server-only', () => ({}));

const request = (headers: Record<string, string>) =>
  new Request('http://localhost/api/bff/email-codes', { method: 'POST', body: '{"email":"a@test.com"}', headers });

describe('clientIpHeaders', () => {
  beforeEach(() => vi.stubEnv('BFF_SECRET', 'secret'));
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.unstubAllGlobals();
  });

  it('Vercel이 알려 준 IP와 비밀값을 함께 넘긴다', () => {
    expect(clientIpHeaders(request({ 'x-vercel-forwarded-for': '203.0.113.7' })))
      .toEqual({ 'x-attacca-client-ip': '203.0.113.7', 'x-attacca-bff-secret': 'secret' });
  });

  it('브라우저가 꾸밀 수 있는 헤더는 쓰지 않는다', () => {
    expect(clientIpHeaders(request({ 'x-forwarded-for': '1.1.1.1', 'x-attacca-client-ip': '1.1.1.1' }))).toEqual({});
  });

  it('비밀값이 없으면 아무것도 넘기지 않는다', () => {
    vi.stubEnv('BFF_SECRET', '');
    expect(clientIpHeaders(request({ 'x-vercel-forwarded-for': '203.0.113.7' }))).toEqual({});
  });

  it('메일 코드를 요청할 때 BE에 IP를 넘긴다', async () => {
    const fetchMock = vi.fn(async () => Response.json({ success: true, data: null, error: null }));
    vi.stubGlobal('fetch', fetchMock);

    await POST(request({ 'x-vercel-forwarded-for': '203.0.113.7' }));

    const [, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit];
    expect(init.headers).toMatchObject({ 'x-attacca-client-ip': '203.0.113.7', 'x-attacca-bff-secret': 'secret' });
  });
});
