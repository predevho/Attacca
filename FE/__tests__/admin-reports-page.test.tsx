import { describe, it, expect, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';

const router = { push: vi.fn(), back: vi.fn(), replace: vi.fn() };
vi.mock('next/navigation', () => ({ useRouter: () => router, useParams: () => ({ type: 'PERFORMANCE', id: '7' }) }));
const getBff = vi.fn(); const postBff = vi.fn();
vi.mock('@/lib/api', () => ({
  getBff: (p: string, a?: number) => getBff(p, a), postBff: (p: string, b: unknown, a: number) => postBff(p, b, a),
}));

import AdminReportsPage from '@/app/admin/reports/page';
import AdminReportPage from '@/app/admin/reports/[type]/[id]/page';

const CASE = '/api/bff/admin/reports/targets/PERFORMANCE/7';
const member = (nickname: string) => ({ id: 2, nickname, verified: false });
const report = (id: number, over = {}) => ({ id, reporter: member('신고자'), reason: 'FAKE', description: '공연장에 없는 공연입니다.', changedSince: false, createdAt: '2026-12-29T15:00:00', ...over });
const base = { targetType: 'PERFORMANCE', targetId: 7, title: '가짜 음악회', owner: member('주최자'), state: 'VISIBLE', contentVersion: 4, openCount: 2, reports: [report(11), report(12, { changedSince: true })], decisions: [] as unknown[] };
const decision = { id: 31, action: 'HIDE', reason: '확인되지 않습니다.', decidedBy: member('관리자'), createdAt: '2026-12-29T16:00:00' };
const ok = (data: unknown) => ({ ok: true, status: 200, data });
const page = (items: unknown[]) => ok({ items, nextCursor: null, hasNext: false });
let replies: Record<string, unknown>;
const click = (name: string) => fireEvent.click(screen.getByRole('button', { name }));

beforeEach(() => {
  [router.push, getBff, postBff].forEach((f) => f.mockReset());
  replies = { '/api/bff/me/identity': ok({ id: 1, nickname: '관리자', role: 'ADMIN', verified: false }), [CASE]: ok(base) };
  getBff.mockImplementation(async (p: string) => replies[p]);
});

describe('신고 목록', () => {
  it('처리할 신고와 숨긴 것을 나눠 보여준다', async () => {
    const row = { targetType: 'PERFORMANCE', targetId: 7, title: '가짜 음악회', state: 'VISIBLE', openCount: 2, at: '2026-12-29T15:00:00' };
    replies['/api/bff/admin/reports/open'] = page([row]);
    replies['/api/bff/admin/reports/hidden'] = page([]);
    render(<AdminReportsPage />);
    expect(await screen.findByRole('link', { name: '가짜 음악회' })).toHaveAttribute('href', '/admin/reports/PERFORMANCE/7');
    expect(screen.getByText(/신고 2건/)).toBeInTheDocument();
    expect(getBff).toHaveBeenCalledWith('/api/bff/admin/reports/open', 1);
    click('숨긴 것');
    expect(await screen.findByText('숨긴 것이 없습니다')).toBeInTheDocument();
  });

  it('관리자가 아니면 홈으로 보내고 목록을 읽지 않는다', async () => {
    replies['/api/bff/me/identity'] = ok({ id: 3, nickname: '회원', role: 'USER', verified: true });
    render(<AdminReportsPage />);
    await waitFor(() => expect(router.push).toHaveBeenCalledWith('/'));
    expect(getBff).not.toHaveBeenCalledWith('/api/bff/admin/reports/open', expect.anything());
  });
});

describe('신고 처리', () => {
  it('신고 뒤 내용이 바뀐 신고를 알리고, 공개 중이면 되돌리기는 없다', async () => {
    render(<AdminReportPage />);
    expect(await screen.findAllByText('공연장에 없는 공연입니다.')).toHaveLength(2);
    expect(screen.getAllByText('신고한 뒤 공연 내용이 바뀌었습니다.')).toHaveLength(1);
    expect(screen.queryByRole('button', { name: '다시 공개하기' })).not.toBeInTheDocument();
  });

  it('본 상태를 함께 보내 숨기고 새로 읽는다', async () => {
    postBff.mockImplementation(async () => { replies[CASE] = ok({ ...base, state: 'HIDDEN', openCount: 0, reports: [], decisions: [decision] }); return ok(null); });
    render(<AdminReportPage />);
    await screen.findByRole('button', { name: '숨기기' });
    click('숨기기'); click('숨기기');
    expect(screen.getByText('사유를 적어 주세요.')).toBeInTheDocument();
    expect(postBff).not.toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText('숨기기 사유'), { target: { value: ' 확인되지 않습니다. ' } });
    click('숨기기');
    expect(await screen.findByRole('button', { name: '다시 공개하기' })).toBeInTheDocument();
    expect(postBff).toHaveBeenCalledWith(`${CASE}/decisions`, { action: 'HIDE', reason: '확인되지 않습니다.', contentVersion: 4, lastDecisionId: null, upToReportId: 12 }, 1);
    expect(screen.getByText('처리했습니다: 숨김')).toHaveFocus();
    expect(screen.queryByRole('button', { name: '문제없음' })).not.toBeInTheDocument();
  });

  it('그 사이 바뀌었으면 새로 읽고, 적던 사유는 남긴다', async () => {
    postBff.mockImplementation(async () => {
      replies[CASE] = ok({ ...base, contentVersion: 5 });
      return { ok: false, status: 409, message: '그 사이 바뀌었습니다.' };
    });
    render(<AdminReportPage />);
    await screen.findByRole('button', { name: '숨기기' });
    click('숨기기');
    fireEvent.change(screen.getByLabelText('숨기기 사유'), { target: { value: '확인되지 않습니다.' } });
    click('숨기기');
    expect(await screen.findByRole('alert')).toHaveTextContent('그 사이 바뀌었습니다.');
    fireEvent.click(await screen.findByRole('button', { name: '숨기기' }));
    expect(screen.getByLabelText('숨기기 사유')).toHaveValue('확인되지 않습니다.');
    click('숨기기');
    await waitFor(() => expect(postBff.mock.calls[1]?.[1]).toMatchObject({ contentVersion: 5 }));
  });

  it('관리자만 보는 사유가 작성자에게 보이는 사유로 옮겨 가지 않는다', async () => {
    render(<AdminReportPage />);
    await screen.findByRole('button', { name: '문제없음' });
    click('문제없음');
    fireEvent.change(screen.getByLabelText('문제없음 사유'), { target: { value: '신고자에게 확인함' } });
    click('닫기');
    expect(screen.getByRole('button', { name: '문제없음' })).toHaveFocus();
    click('숨기기');
    expect(screen.getByLabelText('숨기기 사유')).toHaveValue('');
    click('숨기기');
    expect(screen.getByLabelText('숨기기 사유')).toHaveFocus();
  });

  it('내가 올린 공연의 신고는 다른 관리자가 처리한다고 알린다', async () => {
    replies[CASE] = { ok: false, status: 403 };
    render(<AdminReportPage />);
    expect(await screen.findByText(/다른 관리자가 처리합니다/)).toBeInTheDocument();
  });

  it('작성자가 지운 공연은 신고만 닫을 수 있다', async () => {
    replies[CASE] = ok({ ...base, state: 'DELETED' });
    render(<AdminReportPage />);
    expect(await screen.findByRole('button', { name: '문제없음' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '숨기기' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: '공연 보기' })).not.toBeInTheDocument();
  });
});
