import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

const { getBff, postBff, router } = vi.hoisted(() => ({ getBff: vi.fn(), postBff: vi.fn(), router: { push: vi.fn() } }));
vi.mock('@/lib/api', () => ({ getBff, postBff }));
vi.mock('next/navigation', () => ({ useRouter: () => router }));

import AdminNicknameChangesPage from '@/app/admin/nickname-changes/page';

const PATH = '/api/bff/admin/nickname-changes';
const change = (id: number, name: string | null, status = 'PENDING', decisionReason: string | null = null) => ({
  id, memberId: 7, previousNickname: name && '첼리스트', requestedNickname: name, status, decisionReason, decidedAt: null, createdAt: '2026-12-30T10:00:00' });
let role: string;
let lists: Record<string, unknown[]>;

beforeEach(() => {
  vi.clearAllMocks();
  role = 'ADMIN';
  lists = { PENDING: [change(1, '새이름')] };
  getBff.mockImplementation(async (path: string) => {
    if (path.endsWith('/identity')) return { ok: true, status: 200, data: { id: 1, role } };
    const items = lists[new URL(path, 'http://x').searchParams.get('status')!] ?? [];
    return { ok: true, status: 200, data: { items, nextCursor: null } };
  });
});

describe('닉네임 변경 심사', () => {
  it('이전 이름과 새 이름을 보이고, 승인하면 목록을 다시 읽는다', async () => {
    postBff.mockImplementation(async () => { lists = {}; return { ok: true, status: 200 }; });
    render(<AdminNicknameChangesPage />);
    const approve = await screen.findByRole('button', { name: '새이름 승인' });
    expect(screen.getByText('첼리스트')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '프로필 확인' })).toHaveAttribute('href', '/members/7');
    await userEvent.click(approve);
    expect(await screen.findByText('해당하는 신청이 없습니다.')).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('‘새이름’ 신청을 승인했습니다.');
    expect(postBff).toHaveBeenCalledWith(`${PATH}/1/approve`, undefined, 1);
  });

  it('거절하려면 사유를 적어야 한다', async () => {
    postBff.mockResolvedValue({ ok: true, status: 200 });
    render(<AdminNicknameChangesPage />);
    await userEvent.click(await screen.findByRole('button', { name: '새이름 거절' }));
    await userEvent.click(screen.getByRole('button', { name: '거절하기' }));
    expect(screen.getByRole('alert')).toHaveTextContent('처리 사유를 입력해 주세요.');
    expect(postBff).not.toHaveBeenCalled();
    await userEvent.type(screen.getByLabelText('거절 사유'), ' 단체 이름입니다 ');
    await userEvent.click(screen.getByRole('button', { name: '거절하기' }));
    expect(postBff).toHaveBeenCalledWith(`${PATH}/1/reject`, { reason: '단체 이름입니다' }, 1);
  });

  it('그 사이 취소된 신청이면 이유를 알리고 목록을 다시 읽는다', async () => {
    postBff.mockImplementation(async () => { lists = {}; return { ok: false, status: 409, message: '이미 종결된 신청입니다.' }; });
    render(<AdminNicknameChangesPage />);
    await userEvent.click(await screen.findByRole('button', { name: '새이름 승인' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('이미 종결된 신청입니다.');
    expect(await screen.findByText('해당하는 신청이 없습니다.')).toBeInTheDocument();
  });

  it('끝난 신청은 사유만 보이고, 탈퇴한 회원의 이름은 지워졌다고 보인다', async () => {
    lists.REJECTED = [change(2, null, 'REJECTED'), change(3, '단체', 'REJECTED', '단체 이름입니다')];
    render(<AdminNicknameChangesPage />);
    await userEvent.click(await screen.findByRole('button', { name: '거절됨' }));
    expect(await screen.findByText('거절 사유: 단체 이름입니다')).toBeInTheDocument();
    expect(screen.getAllByText('지워진 이름')).toHaveLength(2);
    expect(screen.queryByRole('button', { name: /승인$/ })).not.toBeInTheDocument();
  });

  it('관리자가 아니면 홈으로 보낸다', async () => {
    role = 'USER';
    render(<AdminNicknameChangesPage />);
    await waitFor(() => expect(router.push).toHaveBeenCalledWith('/'));
    expect(getBff).toHaveBeenCalledTimes(1);
  });
});
