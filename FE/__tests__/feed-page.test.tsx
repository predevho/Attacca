import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const push = vi.fn();
const router = { push };
let search = '';
const reloadPage = vi.fn();
vi.mock('@/lib/reloadPage', () => ({ reloadPage: () => reloadPage() }));
vi.mock('next/navigation', () => ({ useRouter: () => router, useSearchParams: () => new URLSearchParams(search) }));
const getBff = vi.fn();
const postBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (...a: unknown[]) => getBff(...a), postBff: (...a: unknown[]) => postBff(...a), deleteBff: vi.fn() }));

import FeedPage from '@/app/feed/page';

import { likeStore } from '@/lib/feed/likeStore';

const post = (id: number) => ({ id, author: { id: 5, nickname: '글쓴이', verified: false }, content: `글${id}`, likeCount: 1, commentCount: 0, likedByMe: false, createdAt: '2026-12-01T10:00:00', updatedAt: '2026-12-01T10:00:00' });
const ok = (data: unknown) => ({ ok: true, status: 200, data, message: null });
let pages: Record<string, unknown>;
let identity: unknown;

beforeEach(() => {
  search = '';
  likeStore.clear();
  vi.clearAllMocks();
  (globalThis as unknown as { __io: { reset(): void } }).__io.reset();
  identity = ok({ id: 5, nickname: '나', role: 'USER', verified: false });
  pages = { '/api/bff/feed/posts?scope=ALL': ok({ items: [post(3), post(2)], nextCursor: null }) };
  getBff.mockImplementation(async (path: string) => path.includes('identity') ? identity : pages[path] ?? { ok: false, status: 500, message: 'x' });
});
const open = () => render(<FeedPage />);

describe('피드 목록', () => {
  it('글을 보여주고, 글쓰기는 링크다', async () => {
    open();
    expect(screen.getByRole('status')).toHaveTextContent('불러오는 중');
    expect(await screen.findByText('글3')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /글쓰기/ })).toHaveAttribute('href', '/feed/new');
  });

  it('첫 목록을 못 불러오면 글이 없다고 하지 않고 다시 시도하게 한다', async () => {
    pages = {};
    open();
    expect(await screen.findByText(/피드를 불러오지 못했습니다/)).toBeInTheDocument();
    expect(screen.queryByText(/아직 올라온 글이 없습니다/)).not.toBeInTheDocument();
    pages = { '/api/bff/feed/posts?scope=ALL': ok({ items: [post(3)], nextCursor: null }) };
    fireEvent.click(screen.getByRole('button', { name: '다시 시도' }));
    expect(await screen.findByText('글3')).toBeInTheDocument();
  });

  it('글이 없으면 첫 글을 권한다', async () => {
    pages = { '/api/bff/feed/posts?scope=ALL': ok({ items: [], nextCursor: null }) };
    open();
    expect(await screen.findByText('아직 올라온 글이 없습니다')).toBeInTheDocument();
  });

  it('다음 쪽을 못 불러와도 받은 글은 두고 그 쪽만 다시 읽는다', async () => {
    pages = { '/api/bff/feed/posts?scope=ALL': ok({ items: [post(3)], nextCursor: 3 }) };
    open();
    await screen.findByText('글3');
    act(() => { (globalThis as unknown as { __io: { trigger(): void } }).__io.trigger(); });
    fireEvent.click(await screen.findByRole('button', { name: '다시 시도' }));
    pages['/api/bff/feed/posts?scope=ALL&cursor=3'] = ok({ items: [post(2)], nextCursor: null });
    fireEvent.click(await screen.findByRole('button', { name: '다시 시도' }));
    expect(await screen.findByText('글2')).toBeInTheDocument();
    expect(screen.getByText('글3')).toBeInTheDocument();
  });

  it('좋아요가 실패하면 그 글만 되돌린다', async () => {
    postBff.mockResolvedValue({ ok: false, status: 409, message: 'x' });
    open();
    await screen.findByText('글3');
    fireEvent.click(screen.getAllByRole('button', { name: '좋아요 1개' })[0]);
    expect(screen.getByRole('button', { name: '좋아요 2개' })).toBeInTheDocument();
    await waitFor(() => expect(screen.getAllByRole('button', { name: '좋아요 1개' })).toHaveLength(2));
    expect(screen.getAllByRole('alert')).toHaveLength(1);
  });

  it('서버 오류로 신원을 모르면 로그인으로 보내지 않는다. 401이면 보낸다', async () => {
    identity = { ok: false, status: 503, message: 'x' };
    const { unmount } = open();
    expect(await screen.findByText(/정보를 불러오지 못했습니다/)).toBeInTheDocument();
    expect(push).not.toHaveBeenCalled();
    unmount();
    identity = { ok: false, status: 401, message: 'x' };
    open();
    await waitFor(() => expect(push).toHaveBeenCalledWith('/login'));
  });

  it('누구인지 확인하기 전에는 글을 읽지 않고, 그 계정일 때만 읽는다', async () => {
    let answer!: (v: unknown) => void;
    identity = new Promise((resolve) => { answer = resolve; });
    open();
    expect(getBff).toHaveBeenCalledTimes(1);
    answer(ok({ id: 5, nickname: '나', role: 'USER', verified: false }));
    await screen.findByText('글3');
    expect(getBff).toHaveBeenLastCalledWith('/api/bff/feed/posts?scope=ALL', 5);
  });

  it('다른 계정으로 바뀌었으면 화면을 다시 연다', async () => {
    pages = { '/api/bff/feed/posts?scope=ALL': { ok: false, status: 409, message: 'x' } };
    open();
    await waitFor(() => expect(reloadPage).toHaveBeenCalledTimes(1));
  });

  it('계정이 바뀌었다는 응답이 늦게 와도, 이미 떠났으면 다른 화면을 다시 열지 않는다', async () => {
    let answer!: (v: unknown) => void;
    pages = { '/api/bff/feed/posts?scope=ALL': new Promise((resolve) => { answer = resolve; }) };
    const { unmount } = open();
    await waitFor(() => expect(getBff).toHaveBeenCalledTimes(2));
    unmount();
    await act(async () => { answer({ ok: false, status: 409, message: 'x' }); });
    expect(reloadPage).not.toHaveBeenCalled();
  });
});

describe('팔로잉 탭', () => {
  const FOLLOWING = '/api/bff/feed/posts?scope=FOLLOWING';
  const COUNTS = '/api/bff/members/me/follow-counts';
  beforeEach(() => { search = 'tab=following'; });

  it('팔로우한 사람의 글만 읽는다', async () => {
    pages = { [FOLLOWING]: ok({ items: [post(8)], nextCursor: null }) };
    open();
    expect(await screen.findByText('글8')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '팔로잉' })).toHaveAttribute('aria-current', 'page');
    expect(screen.getByRole('link', { name: '전체' })).not.toHaveAttribute('aria-current');
  });

  it('탭을 바꾸면 앞 탭의 글을 남기지 않는다', async () => {
    pages[FOLLOWING] = ok({ items: [post(8)], nextCursor: null });
    const { rerender } = open();
    await screen.findByText('글8');
    search = '';
    rerender(<FeedPage />);
    expect(screen.queryByText('글8')).not.toBeInTheDocument();
    expect(await screen.findByText('글3')).toBeInTheDocument();
  });

  it.each([
    [ok({ following: 0, followers: 2 }), '아직 팔로우한 사람이 없습니다'],
    [ok({ following: 3, followers: 0 }), '팔로우한 사람의 글이 아직 없습니다'],
    [{ ok: false, status: 502, message: 'x' }, '팔로우한 사람의 글이 아직 없습니다'],
  ])('비었으면 이유를 구분한다 %#', async (counts, title) => {
    pages = { [FOLLOWING]: ok({ items: [], nextCursor: null }), [COUNTS]: counts };
    open();
    expect(await screen.findByText(title)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '전체 글 보기' })).toHaveAttribute('href', '/feed');
  });
});
