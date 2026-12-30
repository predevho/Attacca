// @vitest-environment node
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { okFetch } from './helpers/fetchMock';

const jar: Record<string, string> = { access_token: 'A' };
const cookieStore = {
  set: vi.fn((n: string, v: string) => { jar[n] = v; }),
  delete: vi.fn((n: string) => { delete jar[n]; }),
  get: (n: string) => (n in jar ? { value: jar[n] } : undefined),
};
vi.mock('next/headers', () => ({ cookies: async () => cookieStore, headers: async () => new Headers() }));

beforeEach(() => vi.clearAllMocks());
afterEach(() => vi.unstubAllGlobals());

function beJson(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json' } });
}

describe('BFF 공연 라우트', () => {
  it('취소는 사유를 BE의 취소 경로로 전달', async () => {
    const f = okFetch(); vi.stubGlobal('fetch', f);
    const { POST } = await import('@/app/api/bff/performances/[id]/cancel/route');
    await POST(new Request('http://x', { method: 'POST', body: '{"reason":"부상"}' }), { params: Promise.resolve({ id: '7' }) });
    expect(String(f.mock.calls[0][0])).toContain('/api/v1/performances/7/cancel');
    expect(f.mock.calls[0][1]).toMatchObject({ method: 'POST', body: '{"reason":"부상"}' });
  });

  it('POST 등록은 본문을 BE로 전달', async () => {
    const f = vi.fn(async (_url?: RequestInfo | URL, _init?: RequestInit) => beJson({ success: true, data: { id: 1 }, error: null }));
    vi.stubGlobal('fetch', f);
    const { POST } = await import('@/app/api/bff/performances/route');
    const res = await POST(new Request('http://x', { method: 'POST', body: JSON.stringify({ title: '공연' }) }));
    expect(res.status).toBe(200);
    expect((f.mock.calls[0][1] as RequestInit).method).toBe('POST');
  });

  it('PUT 단건 수정은 BE 단건 경로', async () => {
    const f = okFetch(); vi.stubGlobal('fetch', f);
    const { PUT } = await import('@/app/api/bff/performances/[id]/route');
    await PUT(new Request('http://x', { method: 'PUT', body: '{}' }), { params: Promise.resolve({ id: '7' }) });
    expect(String(f.mock.calls[0][0])).toContain('/api/v1/performances/7');
  });

  it('DELETE 단건은 BE 단건 경로', async () => {
    const f = okFetch(); vi.stubGlobal('fetch', f);
    const { DELETE } = await import('@/app/api/bff/performances/[id]/route');
    await DELETE(new Request('http://x', { method: 'DELETE' }), { params: Promise.resolve({ id: '7' }) });
    expect((f.mock.calls[0][1] as RequestInit).method).toBe('DELETE');
    expect(String(f.mock.calls[0][0])).toContain('/api/v1/performances/7');
  });

  it('포스터는 올려 둔 파일 번호를 BE 포스터 경로로 전달', async () => {
    const f = okFetch(); vi.stubGlobal('fetch', f);
    const { PUT } = await import('@/app/api/bff/performances/[id]/poster/route');
    await PUT(new Request('http://x', { method: 'PUT', body: '{"uploadId":3}' }), { params: Promise.resolve({ id: '7' }) });
    expect(String(f.mock.calls[0][0])).toContain('/api/v1/performances/7/poster');
    expect(f.mock.calls[0][1]).toMatchObject({ method: 'PUT', body: '{"uploadId":3}' });
  });
});
