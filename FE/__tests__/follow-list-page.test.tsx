import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const router = { push: vi.fn(), back: vi.fn() };
vi.mock('next/navigation', () => ({ useRouter: () => router }));
const reloadPage = vi.fn();
vi.mock('@/lib/reloadPage', () => ({ reloadPage: () => reloadPage() }));
const getBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (...a: unknown[]) => getBff(...a) }));

import FollowersPage from '@/app/profile/followers/page';
import FollowingPage from '@/app/profile/following/page';

const io = () => (globalThis as unknown as { __io: { reset(): void; trigger(): void } }).__io;
const ok = (data: unknown) => ({ ok: true, status: 200, data, message: null });
const member = (id: number, nickname: string) => ({ id, nickname, verified: id === 2, profileImageUrl: null, hasProfile: true });
let replies: Record<string, unknown>;

beforeEach(() => {
  vi.clearAllMocks();
  io().reset();
  replies = { '/api/bff/me/identity': ok({ id: 1 }) };
  getBff.mockImplementation(async (path: string) => replies[path] ?? { ok: false, status: 502, message: 'x' });
});

describe('팔로우 목록', () => {
  it('프로필로 연결하고 다음 쪽을 이어 읽는다', async () => {
    replies['/api/bff/members/me/following'] = ok({ items: [member(2, '첼리스트')], nextCursor: 40 });
    replies['/api/bff/members/me/following?cursor=40'] = ok({ items: [member(3, '바순')], nextCursor: null });
    render(<FollowingPage />);
    expect(await screen.findByRole('link', { name: /첼리스트/ })).toHaveAttribute('href', '/members/2');
    expect(getBff).toHaveBeenLastCalledWith('/api/bff/members/me/following', 1);
    act(() => io().trigger());
    expect(await screen.findByRole('link', { name: /바순/ })).toBeInTheDocument();
  });

  it.each([
    [FollowingPage, 'following', '아직 팔로우한 사람이 없습니다'],
    [FollowersPage, 'followers', '아직 나를 팔로우한 사람이 없습니다'],
  ])('비어 있는 것과 읽지 못한 것을 구분한다 %#', async (Page, kind, empty) => {
    render(<Page />);
    fireEvent.click(await screen.findByRole('button', { name: '다시 시도' }));
    expect(screen.queryByText(empty)).not.toBeInTheDocument();
    replies[`/api/bff/members/me/${kind}`] = ok({ items: [], nextCursor: null });
    fireEvent.click(await screen.findByRole('button', { name: '다시 시도' }));
    expect(await screen.findByText(empty)).toBeInTheDocument();
  });

  it('다른 계정으로 바뀌었으면 화면을 다시 열고, 로그인이 끝났으면 로그인으로 보낸다', async () => {
    replies['/api/bff/members/me/followers'] = { ok: false, status: 409, message: 'x' };
    const first = render(<FollowersPage />);
    await waitFor(() => expect(reloadPage).toHaveBeenCalledTimes(1));
    first.unmount();
    replies['/api/bff/members/me/followers'] = { ok: false, status: 401, message: 'x' };
    render(<FollowersPage />);
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(expect.stringMatching(/^\/login/)));
  });
});
