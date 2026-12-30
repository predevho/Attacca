import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor, within } from '@testing-library/react';

const router = { push: vi.fn() };
vi.mock('next/navigation', () => ({ useRouter: () => router }));
const getBff = vi.fn(); const postBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (...a: unknown[]) => getBff(...a), postBff: (...a: unknown[]) => postBff(...a) }));

import AdminVerifiedPerformersPage from '@/app/admin/verified-performers/page';

const PATH = '/api/bff/admin/verified-performers';
const application = (code: string) => ({
  id: 1, memberId: 5, applicant: null, statement: '5년', evidenceUrls: [], status: 'PENDING', decisionReason: null, decidedBy: null,
  decidedAt: null, createdAt: '2026-12-30T10:00:00', agreedPublicProfile: true, ownershipCode: { code, expiresAt: '2099-01-06T09:00:00' },
});
let identity: unknown;
let items: unknown[];
const click = (name: string) => fireEvent.click(screen.getByRole('button', { name }));

beforeEach(() => {
  [router.push, getBff, postBff].forEach((f) => f.mockReset());
  identity = { ok: true, status: 200, data: { id: 9, nickname: 'Adm', role: 'ADMIN', verified: false } };
  items = [application('ATTA-2222-3333-4444')];
  getBff.mockImplementation(async (p: string) => (p.startsWith('/api/bff/me/identity') ? identity : { ok: true, status: 200, data: { items, nextCursor: null } }));
});

async function approve() {
  fireEvent.click(await screen.findByRole('button', { name: '회원 #5 승인' }));
  fireEvent.change(within(screen.getByRole('form', { name: '회원 #5 승인하기' })).getByLabelText('확인한 내용'), { target: { value: '블로그 소개' } });
  click('승인하기');
}

describe('인증 연주자 심사', () => {
  it('관리자가 아니면 홈으로 보내고 목록을 읽지 않는다', async () => {
    identity = { ok: true, status: 200, data: { id: 9, nickname: 'n', role: 'USER', verified: false } };
    render(<AdminVerifiedPerformersPage />);
    await waitFor(() => expect(router.push).toHaveBeenCalledWith('/'));
    expect(getBff).toHaveBeenCalledTimes(1);
  });

  it('비로그인이면 로그인으로 보낸다', async () => {
    identity = { ok: false, status: 401, message: 'x' };
    render(<AdminVerifiedPerformersPage />);
    await waitFor(() => expect(router.push).toHaveBeenCalledWith('/login'));
  });

  it('본 코드와 확인한 내용을 보내 승인하고 목록을 다시 읽는다', async () => {
    postBff.mockImplementation(async () => { items = []; return { ok: true, status: 200 }; });
    render(<AdminVerifiedPerformersPage />);
    await approve();
    expect(await screen.findByText('해당하는 신청이 없습니다.')).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('‘회원 #5’ 신청을 승인했습니다.');
    expect(postBff).toHaveBeenCalledWith(`${PATH}/applications/1/approve`, { ownershipCode: 'ATTA-2222-3333-4444', checkedEvidence: '블로그 소개' }, 9);
    expect(getBff).toHaveBeenCalledWith(`${PATH}/applications?status=PENDING`, 9);
  });

  it('그 사이 코드가 바뀌었으면 알리고 새 코드를 보여준다', async () => {
    postBff.mockImplementation(async () => { items = [application('ATTA-5555-6666-7777')]; return { ok: false, status: 409, message: '신청자가 코드를 새로 받았습니다.' }; });
    render(<AdminVerifiedPerformersPage />);
    await approve();
    expect(await screen.findByRole('alert')).toHaveTextContent('코드를 새로 받았습니다');
    expect(await screen.findByText('ATTA-5555-6666-7777')).toBeInTheDocument();
  });

  it('직접 지정한다', async () => {
    postBff.mockResolvedValue({ ok: true, status: 200 });
    render(<AdminVerifiedPerformersPage />);
    fireEvent.change(await screen.findByLabelText('회원 번호'), { target: { value: '7' } });
    fireEvent.change(screen.getByLabelText('확인한 내용'), { target: { value: '공식 이메일' } });
    fireEvent.click(screen.getByText('인증 연주자로 지정'));
    await waitFor(() => expect(postBff).toHaveBeenCalledWith(`${PATH}/grant`, { memberId: 7, checkedEvidence: '공식 이메일', reason: null }, 9));
  });
});
