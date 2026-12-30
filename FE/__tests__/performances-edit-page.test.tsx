import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { mockUploads, uploadFile } from './helpers/uploadMock';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';

const router = { push: vi.fn(), back: vi.fn() };
vi.mock('next/navigation', () => ({ useRouter: () => router, useParams: () => ({ id: '1' }) }));
const getBff = vi.fn(); const putBff = vi.fn();
vi.mock('@/lib/api', () => ({
  getBff: (p: string) => getBff(p), putBff: (p: string, b: unknown, a: number) => putBff(p, b, a), 
}));
vi.mock('@/lib/uploads/uploadFile', (original) => mockUploads(original));

import EditPerformancePage from '@/app/performances/[id]/edit/page';

const png = (name = 'p.png', type = 'image/png', size = 1) => new File([new Uint8Array(size)], name, { type });
const pick = (file: File) => fireEvent.change(screen.getByLabelText(/^포스터/), { target: { files: [file] } });
const click = (name: string) => fireEvent.click(screen.getByRole('button', { name }));
const revoke = vi.fn();

const perf = {
  id: 1, organizer: { id: 5, nickname: '주최자', verified: true }, title: '가을 리사이틀',
  description: '설명', performedAt: '2027-09-01T19:30:00', venue: '예술의전당', program: '',
  ticketInfo: '', ticketUrl: '', posterImageUrl: 'http://x/old.png', cancellation: null, previousSchedules: [], createdAt: 'x', updatedAt: 'x',
};
let me: { id: number };

beforeEach(() => {
  [router.push, getBff, putBff, uploadFile, revoke].forEach((f) => f.mockReset());
  uploadFile.mockResolvedValue({ ok: true, data: 31 });
  vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: () => 'blob:preview', revokeObjectURL: revoke }));
  me = { id: 5 };
  getBff.mockImplementation(async (p: string) => (p.includes('identity')
    ? { ok: true, data: { ...me, nickname: '나', role: 'USER', verified: true } } : { ok: true, data: perf }));
  putBff.mockResolvedValue({ ok: true, data: perf });
});
afterEach(() => { vi.unstubAllGlobals(); });

describe('공연 수정', () => {
  it('기존 값과 포스터를 채우고, 저장하면 상세로 간다', async () => {
    render(<EditPerformancePage />);
    const title = await screen.findByLabelText('공연명');
    expect(title).toHaveValue('가을 리사이틀');
    expect(screen.getByRole('img', { name: '지금 포스터' })).toHaveAttribute('src', 'http://x/old.png');
    fireEvent.change(title, { target: { value: '수정됨' } });
    click('저장');
    await waitFor(() => expect(router.push).toHaveBeenCalledWith('/performances/1'));
    expect(putBff).toHaveBeenCalledWith('/api/bff/performances/1', expect.objectContaining({ title: '수정됨' }), 5);
    expect(uploadFile).not.toHaveBeenCalled();
  });

  it('포스터는 고를 때가 아니라 저장할 때 글 다음으로 올린다', async () => {
    const order: string[] = [];
    putBff.mockImplementation(async (path: string) => { order.push(path); return { ok: true, data: perf }; });
    uploadFile.mockImplementation(async () => { order.push('파일'); return { ok: true, data: 31 }; });
    render(<EditPerformancePage />);
    await screen.findByLabelText('공연명');
    pick(png());
    expect(uploadFile).not.toHaveBeenCalled();
    click('저장');
    await waitFor(() => expect(router.push).toHaveBeenCalledWith('/performances/1'));
    expect(order).toEqual(['/api/bff/performances/1', '파일', '/api/bff/performances/1/poster']);
    expect(uploadFile).toHaveBeenCalledWith(expect.any(File), 5);
    expect(putBff).toHaveBeenLastCalledWith('/api/bff/performances/1/poster', { uploadId: 31 }, 5);
  });

  it('글 저장에 실패하면 포스터도 바꾸지 않는다', async () => {
    putBff.mockResolvedValue({ ok: false, message: '저장 오류' });
    render(<EditPerformancePage />);
    await screen.findByLabelText('공연명');
    pick(png());
    click('저장');
    expect(await screen.findByText('저장 오류')).toBeInTheDocument();
    expect(uploadFile).not.toHaveBeenCalled();
    expect(screen.getByLabelText('공연명')).toBeEnabled();
  });

  it('주최자가 아니면 폼을 열지 않고 상세로 돌려보낸다', async () => {
    me = { id: 9 };
    render(<EditPerformancePage />);
    await waitFor(() => expect(router.push).toHaveBeenCalledWith('/performances/1'));
    expect(screen.queryByLabelText('공연명')).not.toBeInTheDocument();
  });

  it('취소한 공연이면 폼을 열지 않고 상세로 돌려보낸다', async () => {
    getBff.mockImplementation(async (p: string) => ({ ok: true, data: p.includes('identity')
      ? { ...me, nickname: '나', role: 'USER', verified: true } : { ...perf, cancellation: { reason: '부상', canceledAt: 'x' } } }));
    render(<EditPerformancePage />);
    await waitFor(() => expect(router.push).toHaveBeenCalledWith('/performances/1'));
    expect(screen.queryByLabelText('공연명')).not.toBeInTheDocument();
  });

  it('일시나 장소를 바꾸면 이전 일정이 보인다고 알린다', async () => {
    render(<EditPerformancePage />);
    const venue = await screen.findByLabelText('장소');
    fireEvent.change(screen.getByLabelText('공연명'), { target: { value: '새 제목' } });
    expect(screen.queryByText(/바뀌기 전 일정이 함께/)).not.toBeInTheDocument();
    fireEvent.change(venue, { target: { value: '롯데홀' } });
    expect(screen.getByText(/바뀌기 전 일정이 함께/)).toBeInTheDocument();
    fireEvent.change(venue, { target: { value: '예술의전당' } });
    expect(screen.queryByText(/바뀌기 전 일정이 함께/)).not.toBeInTheDocument();
  });
});
