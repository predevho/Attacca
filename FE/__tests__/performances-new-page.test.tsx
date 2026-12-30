import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { mockUploads, uploadFile } from './helpers/uploadMock';
import { act, render, screen, fireEvent, waitFor } from '@testing-library/react';

const router = { push: vi.fn(), back: vi.fn() };
vi.mock('next/navigation', () => ({ useRouter: () => router, useParams: () => ({ id: '1' }) }));
const getBff = vi.fn(); const postBff = vi.fn(); const putBff = vi.fn();
vi.mock('@/lib/api', () => ({
  getBff: (p: string) => getBff(p), postBff: (p: string, b: unknown, a: number) => postBff(p, b, a), putBff: (p: string, b: unknown, a: number) => putBff(p, b, a),
}));
vi.mock('@/lib/uploads/uploadFile', (original) => mockUploads(original));

import NewPerformancePage from '@/app/performances/new/page';

const png = (name = 'p.png', type = 'image/png', size = 1) => new File([new Uint8Array(size)], name, { type });
const pick = (file: File) => fireEvent.change(screen.getByLabelText(/^포스터/), { target: { files: [file] } });
const click = (name: string) => fireEvent.click(screen.getByRole('button', { name }));
const revoke = vi.fn();

function fillValid() {
  fireEvent.change(screen.getByLabelText('공연명'), { target: { value: '가을 리사이틀' } });
  fireEvent.change(screen.getByLabelText('공연 일시'), { target: { value: '2027-09-01T19:30' } });
  fireEvent.change(screen.getByLabelText('장소'), { target: { value: '예술의전당' } });
}

beforeEach(() => {
  [router.push, getBff, postBff, putBff, uploadFile, revoke].forEach((f) => f.mockReset());
  uploadFile.mockResolvedValue({ ok: true, data: 31 });
  putBff.mockResolvedValue({ ok: true });
  vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: () => 'blob:preview', revokeObjectURL: revoke }));
  getBff.mockResolvedValue({ ok: true, data: { id: 5, nickname: '나', role: 'USER', verified: true } });
  postBff.mockResolvedValue({ ok: true, data: { id: 42 } });
});
afterEach(() => { vi.unstubAllGlobals(); });

describe('공연 올리기', () => {
  it('인증 연주자가 아니어도 올릴 수 있다', async () => {
    getBff.mockResolvedValue({ ok: true, data: { id: 5, nickname: '나', role: 'USER', verified: false } });
    render(<NewPerformancePage />);
    expect(await screen.findByLabelText('공연명')).toBeInTheDocument();
  });

  it('빠뜨린 칸으로 초점을 옮기고 고치면 오류를 지운다', async () => {
    render(<NewPerformancePage />);
    await screen.findByLabelText('공연명');
    fillValid();
    const venue = screen.getByLabelText('장소');
    fireEvent.change(venue, { target: { value: '' } });
    click('올리기');
    expect(venue).toHaveFocus();
    expect(venue).toHaveAccessibleDescription('장소를 입력해 주세요.');
    fireEvent.change(venue, { target: { value: '홀' } });
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(postBff).not.toHaveBeenCalled();
  });

  it('포스터 없이 올리면 상세로 가고, 가는 동안 다시 보내지 않는다', async () => {
    render(<NewPerformancePage />);
    await screen.findByLabelText('공연명');
    fillValid();
    click('올리기');
    await waitFor(() => expect(router.push).toHaveBeenCalledWith('/performances/42'));
    expect(screen.getByRole('button', { name: '올리기 처리 중' })).toBeDisabled();
    expect(uploadFile).not.toHaveBeenCalled();
    expect(postBff).toHaveBeenCalledTimes(1);
  });

  it('포스터만 실패하면 공연을 또 올리지 않고 포스터만 다시 올린다', async () => {
    uploadFile.mockResolvedValueOnce({ ok: false, message: '포스터 오류' });
    render(<NewPerformancePage />);
    await screen.findByLabelText('공연명');
    fillValid();
    pick(png());
    click('올리기');
    expect(await screen.findByText('공연 내용은 저장했습니다. 포스터만 올리지 못했습니다.')).toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent('포스터 오류');
    expect(screen.getByRole('link', { name: '공연 보기' })).toHaveAttribute('href', '/performances/42');
    expect(screen.getByText('p.png')).toBeInTheDocument();
    expect(router.push).not.toHaveBeenCalled();

    click('포스터 다시 올리기');
    await waitFor(() => expect(router.push).toHaveBeenCalledWith('/performances/42'));
    expect(postBff).toHaveBeenCalledTimes(1);
    expect(uploadFile).toHaveBeenCalledTimes(2);
    // 화면을 연 회원의 번호를 함께 보내, 다른 탭에서 바뀐 계정으로 올라가지 않게 한다.
    expect(postBff.mock.calls[0][2]).toBe(5);
    expect(uploadFile).toHaveBeenLastCalledWith(expect.any(File), 5);
    expect(putBff).toHaveBeenCalledExactlyOnceWith('/api/bff/performances/42/poster', { uploadId: 31 }, 5);
  });

  it.each([
    ['서버에 닿지 못했으면 올려 둔 파일을 다시 쓴다', undefined, 1],
    ['서버가 파일을 거절했으면 새로 올린다', 409, 2],
  ])('포스터를 붙이지 못했을 때 %s', async (_name, status, uploads) => {
    putBff.mockResolvedValueOnce({ ok: false, status, message: '붙이지 못함' });
    render(<NewPerformancePage />);
    await screen.findByLabelText('공연명');
    fillValid();
    pick(png());
    click('올리기');
    await screen.findByText('붙이지 못함');
    click('포스터 다시 올리기');
    await waitFor(() => expect(router.push).toHaveBeenCalledWith('/performances/42'));
    expect(uploadFile).toHaveBeenCalledTimes(uploads);
    expect(putBff).toHaveBeenCalledTimes(2);
  });

  it('기다리는 사이 다른 화면으로 갔으면 끌고 가지 않되, 포스터까지는 마저 올린다', async () => {
    let finish!: (v: unknown) => void;
    postBff.mockReturnValue(new Promise((r) => { finish = r; }));
    const { unmount } = render(<NewPerformancePage />);
    await screen.findByLabelText('공연명');
    fillValid();
    pick(png());
    click('올리기');
    unmount();
    await act(async () => { finish({ ok: true, data: { id: 42 } }); });
    expect(uploadFile).toHaveBeenCalledTimes(1);
    expect(router.push).not.toHaveBeenCalled();
  });

  it('올리지 못하면 쓰던 내용과 포스터를 남기고, 포스터는 보내지 않는다', async () => {
    postBff.mockResolvedValue({ ok: false, message: '서버 오류' });
    render(<NewPerformancePage />);
    await screen.findByLabelText('공연명');
    fillValid();
    pick(png());
    click('올리기');
    expect(await screen.findByText('서버 오류')).toBeInTheDocument();
    expect(screen.getByLabelText('공연명')).toHaveValue('가을 리사이틀');
    expect(screen.getByText('p.png')).toBeInTheDocument();
    expect(uploadFile).not.toHaveBeenCalled();
  });
});

describe('포스터 고르기', () => {
  beforeEach(async () => { render(<NewPerformancePage />); await screen.findByLabelText('공연명'); });

  it('미리 보여주고, 취소하면 치우며 메모리를 돌려준다', () => {
    pick(png());
    expect(screen.getByRole('img', { name: '고른 포스터 미리보기' })).toHaveAttribute('src', 'blob:preview');
    click('고르기 취소');
    expect(screen.queryByRole('img')).not.toBeInTheDocument();
    expect(revoke).toHaveBeenCalledWith('blob:preview');
  });

  it.each([
    ['형식', png('a.heic', 'image/heic'), 'JPG, PNG, WebP 이미지만 올릴 수 있습니다.'],
    ['크기', png('a.png', 'image/png', 10 * 1024 * 1024 + 1), '이미지는 10MB까지 올릴 수 있습니다.'],
  ])('%s이 맞지 않으면 알리고 앞서 고른 포스터는 남긴다', async (_name, file, message) => {
    pick(png('좋은.png'));
    await act(async () => { pick(file); });
    expect(screen.getByRole('alert')).toHaveTextContent(message);
    expect(screen.getByText('좋은.png')).toBeInTheDocument();
  });

  it('빈 파일은 고를 때 막고, 고르기를 취소하면 오류도 지운다', () => {
    pick(png());
    pick(png('empty.png', 'image/png', 0));
    expect(screen.getByRole('alert')).toHaveTextContent('빈 파일입니다.');
    click('고르기 취소');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });
});
