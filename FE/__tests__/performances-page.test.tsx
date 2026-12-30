import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { act, render, screen, fireEvent, within } from '@testing-library/react';

let search = '';
const router = { push: vi.fn(), back: vi.fn() };
vi.mock('next/navigation', () => ({ useRouter: () => router, useSearchParams: () => new URLSearchParams(search) }));
const getBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (p: string) => getBff(p) }));

import PerformancesPage, { dynamic } from '@/app/performances/page';

const io = () => (globalThis as unknown as { __io: { trigger: () => void; reset: () => void } }).__io;
const perf = (id: number, performedAt: string) => ({ id, organizer: { nickname: '주최', verified: true }, title: `공연${id}`, description: null,
  performedAt, venue: '홀', program: null, ticketInfo: null, ticketUrl: null, posterImageUrl: null, cancellation: null, previousSchedules: [], createdAt: 'x' });
const page = (items: unknown[], nextCursor: string | null = null) => ({ ok: true, status: 200, data: { items, nextCursor } });
let identity: unknown;
let list: (path: string) => unknown;
const listCalls = () => getBff.mock.calls.map(([p]) => String(p)).filter((p) => !p.includes('identity'));

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-12-29T15:00:00+09:00') });
  getBff.mockReset(); io().reset(); search = '';
  identity = { ok: true, data: { id: 5, nickname: '나', role: 'USER', verified: false } };
  list = () => page([perf(1, '2026-12-30T19:30:00'), perf(2, '2027-01-04T19:30:00')]);
  getBff.mockImplementation(async (p: string) => (p.includes('identity') ? identity : list(p)));
});
afterEach(() => { vi.useRealTimers(); });

describe('공연 목록', () => {
  it('공개 경로로 읽어 달마다 묶어 보여준다', async () => {
    render(<PerformancesPage />);
    const december = await screen.findByRole('region', { name: '12월' });
    expect(within(december).getByRole('link', { name: '공연1' })).toBeInTheDocument();
    expect(within(screen.getByRole('region', { name: '2027년 1월' })).getByRole('link', { name: '공연2' })).toBeInTheDocument();
    expect(listCalls()).toEqual(['/api/bff/public/performances?scope=UPCOMING']);
  });

  it('비회원에게도 보이고, 올리기는 로그인한 회원에게만 보인다', async () => {
    const { unmount } = render(<PerformancesPage />);
    expect(await screen.findByRole('link', { name: '공연 올리기' })).toHaveAttribute('href', '/performances/new');
    unmount();
    identity = { ok: false, status: 401 };
    render(<PerformancesPage />);
    await screen.findByText('공연1');
    expect(screen.queryByRole('link', { name: '공연 올리기' })).not.toBeInTheDocument();
    expect(router.push).not.toHaveBeenCalled();
  });

  it('시기는 주소에 담고, 모르는 값이면 다가오는 공연을 보여준다', async () => {
    search = 'scope=past';
    const { unmount } = render(<PerformancesPage />);
    await screen.findByText('공연1');
    expect(listCalls()).toEqual(['/api/bff/public/performances?scope=PAST']);
    const tabs = within(screen.getByRole('navigation', { name: '공연 시기' }));
    expect(tabs.getByRole('link', { name: '지난' })).toHaveAttribute('aria-current', 'page');
    expect(tabs.getByRole('link', { name: '다가오는' })).toHaveAttribute('href', '/performances');
    unmount();
    search = 'scope=constructor';
    render(<PerformancesPage />);
    await screen.findByText('공연1');
    expect(listCalls().at(-1)).toContain('scope=UPCOMING');
  });

  it('비었을 때와 실패했을 때를 다르게 안내한다', async () => {
    list = () => ({ ok: false, status: 503 });
    render(<PerformancesPage />);
    const retry = await screen.findByRole('button', { name: '다시 시도' });
    expect(screen.queryByText('예정된 공연이 없습니다')).not.toBeInTheDocument();
    list = () => page([]);
    fireEvent.click(retry);
    expect(await screen.findByText('예정된 공연이 없습니다')).toBeInTheDocument();
  });

  it('다음 쪽은 받은 커서로 한 번만 읽는다', async () => {
    list = (p) => (p.includes('cursor') ? page([perf(2, '2027-01-04T19:30:00')]) : page([perf(1, '2026-12-30T19:30:00')], 'a+b'));
    render(<PerformancesPage />);
    await screen.findByText('공연1');
    await act(async () => { io().trigger(); });
    await screen.findByText('공연2');
    expect(listCalls()).toEqual(['/api/bff/public/performances?scope=UPCOMING', '/api/bff/public/performances?scope=UPCOMING&cursor=a%2Bb']);
  });

  it('정적 화면으로 만들지 않는다', () => {
    expect(dynamic).toBe('force-dynamic');
  });
});
