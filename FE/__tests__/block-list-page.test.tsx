import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const router = { push: vi.fn(), back: vi.fn() };
vi.mock('next/navigation', () => ({ useRouter: () => router }));
const reloadPage = vi.fn();
vi.mock('@/lib/reloadPage', () => ({ reloadPage: () => reloadPage() }));
const getBff = vi.fn();
const deleteBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (...a: unknown[]) => getBff(...a), deleteBff: (...a: unknown[]) => deleteBff(...a) }));

import BlocksPage from '@/app/profile/blocks/page';

const BLOCKS = '/api/bff/members/me/blocks';
const ok = (data: unknown) => ({ ok: true, status: 200, data, message: null });
const member = (id: number, nickname: string, hasProfile = true) => ({ id, nickname, verified: false, profileImageUrl: null, hasProfile });
let replies: Record<string, unknown>;

beforeEach(() => {
  vi.clearAllMocks();
  (globalThis as unknown as { __io: { reset(): void } }).__io.reset();
  replies = { '/api/bff/me/identity': ok({ id: 1 }), [BLOCKS]: ok({ items: [member(2, '첼리스트'), member(3, '떠나는이', false)], nextCursor: null }) };
  getBff.mockImplementation(async (path: string) => replies[path] ?? { ok: false, status: 502, message: null });
});

describe('차단한 회원 목록', () => {
  it('풀면 그 줄만 사라지고 알린다. 모두 풀면 비었다고 한다', async () => {
    deleteBff.mockResolvedValue(ok({ blocked: false }));
    render(<BlocksPage />);
    fireEvent.click(await screen.findByRole('button', { name: '첼리스트 님 차단 해제' }));
    expect(await screen.findByRole('status')).toHaveTextContent('첼리스트 님의 차단을 풀었습니다');
    expect(screen.queryByRole('link', { name: '첼리스트' })).not.toBeInTheDocument();
    expect(deleteBff).toHaveBeenCalledExactlyOnceWith('/api/bff/members/2/block', 1);
    fireEvent.click(screen.getByRole('button', { name: '떠나는이 님 차단 해제' }));
    expect(await screen.findByText('차단한 회원이 없습니다')).toBeInTheDocument();
  });

  it('탈퇴를 신청한 회원은 링크 없이 보이고 풀 수 있다', async () => {
    render(<BlocksPage />);
    expect(await screen.findByRole('button', { name: '떠나는이 님 차단 해제' })).toBeEnabled();
    expect(screen.queryByRole('link', { name: '떠나는이' })).not.toBeInTheDocument();
  });

  it('실패하면 줄을 두고 이유를 알린다', async () => {
    deleteBff.mockResolvedValue({ ok: false, status: 502, message: null });
    render(<BlocksPage />);
    fireEvent.click(await screen.findByRole('button', { name: '첼리스트 님 차단 해제' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('차단을 풀지 못했습니다');
    expect(screen.getByRole('link', { name: '첼리스트' })).toBeInTheDocument();
  });

  it('읽지 못한 것을 비었다고 하지 않는다', async () => {
    delete replies[BLOCKS];
    render(<BlocksPage />);
    expect(await screen.findByRole('button', { name: '다시 시도' })).toBeInTheDocument();
    expect(screen.queryByText('차단한 회원이 없습니다')).not.toBeInTheDocument();
  });

  it('계정이 바뀌었으면 화면을 다시 연다. 이미 떠났으면 하지 않는다', async () => {
    let answer!: (v: unknown) => void;
    deleteBff.mockReturnValueOnce(new Promise((resolve) => { answer = resolve; })).mockResolvedValue({ ok: false, status: 409, message: 'x' });
    const first = render(<BlocksPage />);
    fireEvent.click(await screen.findByRole('button', { name: '첼리스트 님 차단 해제' }));
    first.unmount();
    await act(async () => { answer({ ok: false, status: 409, message: 'x' }); });
    expect(reloadPage).not.toHaveBeenCalled();
    render(<BlocksPage />);
    fireEvent.click(await screen.findByRole('button', { name: '첼리스트 님 차단 해제' }));
    await waitFor(() => expect(reloadPage).toHaveBeenCalledTimes(1));
  });
});
