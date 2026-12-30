import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const { postBff } = vi.hoisted(() => ({ postBff: vi.fn() }));
vi.mock('@/lib/api', () => ({ postBff }));

import { imageProblem, uploadableType, uploadFile } from '@/lib/uploads/uploadFile';

const file = (name = '얼굴.png', type = 'image/png', size = 3) => new File([new Uint8Array(size)], name, { type });
const started = { ok: true, status: 200, message: null, data: { uploadId: 31, url: 'https://s3.example/incoming/x?sig', headers: { 'content-type': 'image/png', 'if-none-match': '*' } } };
const put = vi.fn();

beforeEach(() => {
  postBff.mockReset().mockResolvedValueOnce(started).mockResolvedValue({ ok: true, status: 200, message: null });
  put.mockReset().mockResolvedValue(new Response(null, { status: 200 }));
  vi.stubGlobal('fetch', put);
});
afterEach(() => vi.unstubAllGlobals());

describe('저장소에 직접 올리기', () => {
  it('주소를 받아 그대로 올리고, 다 올렸다고 알린 뒤 번호를 돌려준다', async () => {
    const photo = file();
    expect(await uploadFile(photo, 5)).toEqual({ ok: true, status: 200, data: 31, message: null });

    expect(postBff.mock.calls).toEqual([
      ['/api/bff/uploads', { name: '얼굴.png', contentType: 'image/png', size: 3 }, 5],
      ['/api/bff/uploads/31/complete', undefined, 5],
    ]);
    // 다른 회사 서버이므로 로그인 쿠키를 보내지 않는다.
    expect(put).toHaveBeenCalledExactlyOnceWith(started.data.url,
      expect.objectContaining({ method: 'PUT', headers: started.data.headers, body: photo, credentials: 'omit' }));
  });

  it('주소를 받지 못하면 올리지 않고 이유를 돌려준다', async () => {
    postBff.mockReset().mockResolvedValue({ ok: false, status: 429, message: '너무 많습니다' });
    expect(await uploadFile(file(), 5)).toMatchObject({ ok: false, status: 429, message: '너무 많습니다' });
    expect(put).not.toHaveBeenCalled();
  });

  it('올린 답을 못 받아도 실제로 올라갔으면 성공이다', async () => {
    put.mockRejectedValue(new TypeError('network'));
    expect(await uploadFile(file(), 5)).toMatchObject({ ok: true, data: 31 });
  });

  it('올라가지 않았으면 서버가 알려 준 이유로 실패한다', async () => {
    put.mockResolvedValue(new Response(null, { status: 403 }));
    postBff.mockReset().mockResolvedValueOnce(started).mockResolvedValue({ ok: false, status: 409, message: '다시 올려 주세요.' });
    expect(await uploadFile(file(), 5)).toEqual({ ok: false, status: 409, message: '다시 올려 주세요.' });
    expect(postBff).toHaveBeenCalledTimes(2);
  });

  it.each([[undefined], [502]])('확인 요청의 답을 못 받으면(%s) 한 번만 더 묻는다', async (status) => {
    postBff.mockReset().mockResolvedValueOnce(started)
      .mockResolvedValueOnce({ ok: false, status, message: '연결 실패' }).mockResolvedValue({ ok: true, status: 200, message: null });
    expect(await uploadFile(file(), 5)).toMatchObject({ ok: true, data: 31 });
    expect(postBff).toHaveBeenCalledTimes(3);
  });
});

describe('올릴 수 있는 파일', () => {
  it('확장자로 형식을 정하고, 브라우저가 알려 준 형식과 다르면 받지 않는다', () => {
    expect(uploadableType(file('A.JPG', 'image/jpeg'))).toBe('image/jpeg');
    expect(uploadableType(file('a.pdf', ''))).toBe('application/pdf');
    expect(uploadableType(file('a.png', 'text/html'))).toBeNull();
    expect(uploadableType(file('a.svg', 'image/svg+xml'))).toBeNull();
    expect(uploadableType(file('png', ''))).toBeNull();
    expect(uploadableType(file('a.constructor', ''))).toBeNull();
  });

  it('이미지 자리에는 10MB 이하의 사진만 받는다', () => {
    expect(imageProblem(file())).toBeNull();
    expect(imageProblem(file('a.pdf', 'application/pdf'))).toContain('JPG, PNG, WebP');
    expect(imageProblem(file('a.png', 'image/png', 0))).toContain('빈 파일');
    expect(imageProblem(file('a.png', 'image/png', 10 * 1024 * 1024 + 1))).toContain('10MB');
  });
});
