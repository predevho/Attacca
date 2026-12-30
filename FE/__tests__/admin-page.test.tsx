import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';

const push = vi.fn();
vi.mock('next/navigation', () => ({
  useRouter: () => ({ push }),
}));

const getBff = vi.fn();
vi.mock('@/lib/api', () => ({
  getBff: (...args: unknown[]) => getBff(...args),
}));

import AdminPage from '@/app/admin/page';

const ADMIN = { id: 1, nickname: '관리자', role: 'ADMIN', verified: true };

beforeEach(() => {
  vi.clearAllMocks();
  getBff.mockResolvedValue({ ok: true, data: ADMIN, message: null });
});

describe('AdminPage', () => {
  it('관리자에게 운영 메뉴를 보여준다', async () => {
    render(<AdminPage />);

    expect(await screen.findByRole('heading', { name: '관리' })).toBeInTheDocument();
    expect(screen.getByText('운영 업무를 선택하고 처리합니다.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /^공지 관리/ })).toHaveAttribute('href', '/admin/notices');
    expect(screen.queryByRole('link', { name: /^외부 반입 심사/ })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: /^인증 심사/ })).toHaveAttribute('href', '/admin/verified-performers');
    expect(screen.getByRole('link', { name: /^닉네임 변경 심사/ })).toHaveAttribute('href', '/admin/nickname-changes');
  });

  it('신고 메뉴에 처리할 건수를 보여주고, 못 읽으면 건수만 뺀다', async () => {
    const count = '/api/bff/admin/reports/open/count';
    getBff.mockImplementation(async (path: string) => (path === count ? { ok: true, status: 200, data: { count: 3 } } : { ok: true, data: ADMIN }));
    const { unmount } = render(<AdminPage />);
    expect(await screen.findByText('3건')).toBeInTheDocument();
    expect(getBff).toHaveBeenCalledWith(count, 1);
    unmount();
    getBff.mockImplementation(async (path: string) => (path === count ? { ok: false, status: 503 } : { ok: true, data: ADMIN }));
    render(<AdminPage />);
    expect(await screen.findByRole('link', { name: /^신고 처리/ })).toHaveAttribute('href', '/admin/reports');
    expect(screen.queryByText(/\d건/)).not.toBeInTheDocument();
  });

  it('일반 회원은 홈으로 이동시킨다', async () => {
    getBff.mockResolvedValue({ ok: true, data: { ...ADMIN, role: 'USER' }, message: null });
    render(<AdminPage />);

    await waitFor(() => expect(push).toHaveBeenCalledWith('/'));
  });

  it('비로그인 사용자는 로그인으로 이동시킨다', async () => {
    getBff.mockResolvedValue({ ok: false, status: 401, message: '인증 필요' });
    render(<AdminPage />);

    await waitFor(() => expect(push).toHaveBeenCalledWith('/login'));
  });
});
