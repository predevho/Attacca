// @vitest-environment node
import { afterEach, describe, expect, it, vi } from 'vitest';
import { okFetch } from './helpers/fetchMock';

vi.mock('next/headers', () => ({
  cookies: async () => ({ get: (name: string) => (name === 'access_token' ? { value: 'A' } : undefined), set: vi.fn(), delete: vi.fn() }),
  headers: async () => new Headers(),
}));
afterEach(() => vi.unstubAllGlobals());

const params = { params: Promise.resolve({ id: '3' }) };
const post = (body?: unknown) => new Request('http://x', { method: 'POST', body: body === undefined ? undefined : JSON.stringify(body) });

async function call(run: () => Promise<Response>) {
  const f = okFetch();
  vi.stubGlobal('fetch', f);
  await run();
  const [url, init] = f.mock.calls[0] as unknown as [string, RequestInit | undefined];
  return { path: new URL(url).pathname + new URL(url).search, method: init?.method ?? 'GET', body: init?.body };
}

describe('닉네임 변경 신청 라우트', () => {
  it('내 신청을 읽고, 보내고, 취소한다', async () => {
    const mine = await import('@/app/api/bff/members/me/nickname-change/route');
    const path = '/api/v1/members/me/nickname-change';
    expect(await call(() => mine.GET())).toMatchObject({ path, method: 'GET' });
    expect(await call(() => mine.POST(post({ nickname: '새이름' })))).toMatchObject({ path, method: 'POST', body: '{"nickname":"새이름"}' });
    const one = await import('@/app/api/bff/members/me/nickname-change/[id]/route');
    expect(await call(() => one.DELETE(post(), params))).toMatchObject({ path: `${path}/3`, method: 'DELETE' });
  });

  it('관리자 목록, 승인, 거절', async () => {
    const list = await import('@/app/api/bff/admin/nickname-changes/route');
    const approve = await import('@/app/api/bff/admin/nickname-changes/[id]/approve/route');
    const reject = await import('@/app/api/bff/admin/nickname-changes/[id]/reject/route');
    const path = '/api/v1/admin/nickname-changes';
    expect(await call(() => list.GET(new Request('http://x/y?status=REJECTED&cursor=9')))).toMatchObject({ path: `${path}?status=REJECTED&cursor=9` });
    expect(await call(() => approve.POST(post(), params))).toMatchObject({ path: `${path}/3/approve`, method: 'POST' });
    expect(await call(() => reject.POST(post({ reason: 'r' }), params))).toMatchObject({ path: `${path}/3/reject`, method: 'POST', body: '{"reason":"r"}' });
  });

  it('계정 확인 코드를 새로 받는다', async () => {
    const code = await import('@/app/api/bff/verified-performers/applications/[id]/ownership-code/route');
    expect(await call(() => code.POST(post(), params))).toMatchObject({ path: '/api/v1/verified-performers/applications/3/ownership-code', method: 'POST' });
  });

  it('프로필 공개 동의는 화면에서 본 신청 번호로 보낸다', async () => {
    const consent = await import('@/app/api/bff/verified-performers/applications/[id]/public-profile-consent/route');
    expect(await call(() => consent.POST(post(), params))).toMatchObject({ path: '/api/v1/verified-performers/applications/3/public-profile-consent', method: 'POST' });
  });
});
