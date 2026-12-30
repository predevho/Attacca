import { part, REGIONS } from './helpers/recruitment';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { act, render, screen, fireEvent, waitFor, within } from '@testing-library/react';

const push = vi.fn();
const router = { push };
let search = '';
vi.mock('next/navigation', () => ({ useRouter: () => router, useSearchParams: () => new URLSearchParams(search) }));
const getBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (p: string) => getBff(p) }));

import RecruitmentsPage, { dynamic } from '@/app/recruitments/page';

const posting = (id: number, over = {}) => ({
  id, author: { nickname: 'A', verified: false }, title: `공고${id}`, description: null, parts: [part('PIANO', 1)], full: false, region: null, payType: null,
  location: '서울', fee: null, deadline: null, status: 'OPEN', closed: false, createdAt: '', updatedAt: '', ...over,
});
const page = (items: unknown[], nextCursor: string | null = null) => ({ ok: true, status: 200, data: { items, nextCursor } });
const io = () => (globalThis as unknown as { __io: { trigger: () => void; reset: () => void } }).__io;

let list: (path: string) => unknown;
let options: unknown;
let identity: unknown;
let regions: unknown;
const listCalls = () => getBff.mock.calls.map(([p]) => String(p)).filter((p) => p.startsWith('/api/bff/public/recruitments?'));

beforeEach(() => {
  push.mockReset(); getBff.mockReset(); io().reset(); search = '';
  list = () => page([posting(1)]);
  identity = { ok: true, status: 200, data: { id: 9, nickname: 'A', role: 'USER', verified: false } };
  regions = { ok: true, status: 200, data: REGIONS };
  options = { ok: true, status: 200, data: { instruments: [{ code: 'PIANO', label: '피아노' }, { code: 'CELLO', label: '첼로' }] } };
  getBff.mockImplementation(async (p: string) => {
    if (p.startsWith('/api/bff/me/identity')) return identity;
    if (p.startsWith('/api/bff/profile-options')) return options;
    if (p === '/api/bff/public/recruitments/regions') return regions;
    return list(p);
  });
});

describe('구인 목록', () => {
  it('공고 제목은 상세로 가는 링크이고, 악기는 한글로 보인다', async () => {
    render(<RecruitmentsPage />);
    expect(await screen.findByRole('link', { name: '공고1' })).toHaveAttribute('href', '/recruitments/1');
    const row = screen.getByRole('listitem');
    expect(await within(row).findByText('피아노 1명')).toBeInTheDocument();
  });

  it('회원에게 공고 올리기와 내 지원 링크를 준다', async () => {
    render(<RecruitmentsPage />);
    expect(await screen.findByRole('link', { name: '공고 올리기' })).toHaveAttribute('href', '/recruitments/new');
    expect(await screen.findByRole('link', { name: '내 지원' })).toHaveAttribute('href', '/recruitments/applications/me');
  });

  it.each([['비회원', 401], ['신원을 확인하지 못한 사람', 503]])('%s도 목록을 보고, 로그인 화면으로 밀려나지 않는다', async (_who, status) => {
    identity = { ok: false, status, message: 'x' };
    render(<RecruitmentsPage />);
    expect(await screen.findByRole('link', { name: '공고1' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: '내 지원' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: '공고 올리기' })).toHaveAttribute('href', '/recruitments/new');
    expect(push).not.toHaveBeenCalled();
  });

  it('지역과 보수로 걸러 조회하고, 다른 조건을 바꿔도 나머지는 유지한다', async () => {
    search = 'part=CELLO&region=11650&pay=paid';
    render(<RecruitmentsPage />);
    await screen.findByText('공고1');
    expect(listCalls()).toEqual(['/api/bff/public/recruitments?scope=OPEN&instrument=CELLO&region=11650&payType=PAID']);
    await waitFor(() => expect(screen.getByLabelText('지역')).toHaveDisplayValue('서울특별시'));
    expect(screen.getByLabelText('시·군·구')).toHaveDisplayValue('서초구');
    fireEvent.change(screen.getByLabelText('보수'), { target: { value: 'UNPAID' } });
    expect(push).toHaveBeenLastCalledWith('/recruitments?part=CELLO&region=11650&pay=unpaid', { scroll: false });
    fireEvent.change(screen.getByLabelText('시·군·구'), { target: { value: '11' } });
    expect(push).toHaveBeenLastCalledWith('/recruitments?part=CELLO&region=11&pay=paid', { scroll: false });
  });

  it('조건에 맞는 공고가 없으면 조건을 한 번에 지울 수 있다', async () => {
    search = 'scope=all&region=26&pay=paid';
    list = () => page([]);
    render(<RecruitmentsPage />);
    expect(await screen.findByRole('link', { name: '조건 모두 지우기' })).toHaveAttribute('href', '/recruitments?scope=all');
  });

  it('지역 목록만 실패하면 공고는 보여주고 지역만 다시 불러온다', async () => {
    regions = { ok: false, status: 503, message: 'x' };
    render(<RecruitmentsPage />);
    await screen.findByText('공고1');
    const retry = await screen.findByRole('button', { name: '지역 다시 불러오기' });
    regions = { ok: true, status: 200, data: REGIONS };
    fireEvent.click(retry);
    await waitFor(() => expect(screen.queryByRole('button', { name: '지역 다시 불러오기' })).not.toBeInTheDocument());
  });

  it('주소의 상태와 파트로 조회하고, 상태를 바꿔도 파트를 유지한다', async () => {
    search = 'scope=closed&part=CELLO';
    render(<RecruitmentsPage />);
    await screen.findByText('공고1');
    expect(listCalls()).toEqual(['/api/bff/public/recruitments?scope=CLOSED&instrument=CELLO']);
    const tabs = within(screen.getByRole('navigation', { name: '모집 상태' }));
    expect(tabs.getByRole('link', { name: '마감' })).toHaveAttribute('aria-current', 'page');
    expect(tabs.getByRole('link', { name: '모집 중' })).toHaveAttribute('href', '/recruitments?part=CELLO');
    expect(tabs.getByRole('link', { name: '전체' })).toHaveAttribute('href', '/recruitments?scope=all&part=CELLO');
    expect(screen.getByLabelText('모집 파트')).toHaveValue('CELLO');
  });

  it('파트를 고르면 주소를 바꾼다', async () => {
    search = 'scope=all';
    render(<RecruitmentsPage />);
    await screen.findByRole('option', { name: '첼로' });
    fireEvent.change(screen.getByLabelText('모집 파트'), { target: { value: 'CELLO' } });
    expect(push).toHaveBeenCalledWith('/recruitments?scope=all&part=CELLO', { scroll: false });
  });

  it('고른 파트에 공고가 없으면 조건을 지우고 돌아가게 한다', async () => {
    search = 'part=CELLO';
    list = () => page([]);
    render(<RecruitmentsPage />);
    expect(await screen.findByText('지금 모집 중인 공고가 없습니다')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '조건 모두 지우기' })).toHaveAttribute('href', '/recruitments');
  });

  it('없는 파트가 주소에 있으면 알려준다', async () => {
    search = 'part=THEREMIN';
    render(<RecruitmentsPage />);
    expect(await screen.findByText('없는 파트입니다')).toBeInTheDocument();
  });

  it('악기 목록을 못 받았으면 없는 파트라고 하지 않고 목록을 보여준다', async () => {
    search = 'part=CELLO';
    options = { ok: false, status: 503, message: '오류' };
    render(<RecruitmentsPage />);
    expect(await screen.findByText('공고1')).toBeInTheDocument();
    expect(screen.queryByText('없는 파트입니다')).not.toBeInTheDocument();
    expect(screen.getByLabelText('모집 파트')).toHaveValue('CELLO');
    options = { ok: true, status: 200, data: { instruments: [{ code: 'CELLO', label: '첼로' }] } };
    fireEvent.click(screen.getByRole('button', { name: '파트 다시 불러오기' }));
    expect(await screen.findByRole('option', { name: '첼로' })).toBeInTheDocument();
    expect(screen.queryByText('파트 목록을 불러오지 못했습니다.')).not.toBeInTheDocument();
  });

  it('첫 조회가 실패하면 빈 목록이라고 하지 않고, 다시 시도하면 이어서 보여준다', async () => {
    list = () => ({ ok: false, status: 503, message: '오류' });
    render(<RecruitmentsPage />);
    const retry = await screen.findByRole('button', { name: '다시 시도' });
    expect(screen.queryByText('지금 모집 중인 공고가 없습니다')).not.toBeInTheDocument();
    list = () => page([posting(1)]);
    fireEvent.click(retry);
    expect(await screen.findByText('공고1')).toBeInTheDocument();
  });

  it('다음 쪽이 실패해도 받은 공고는 남기고, 실패한 쪽만 다시 읽는다', async () => {
    let failing = true;
    list = (p) => {
      if (!p.includes('cursor=')) return page([posting(1)], 'next');
      return failing ? { ok: false, status: 503, message: '오류' } : page([posting(2)]);
    };
    render(<RecruitmentsPage />);
    await screen.findByText('공고1');
    await act(async () => { io().trigger(); });
    const retry = await screen.findByRole('button', { name: '다시 시도' });
    expect(screen.getByText('공고1')).toBeInTheDocument();

    failing = false;
    fireEvent.click(retry);
    expect(await screen.findByText('공고2')).toBeInTheDocument();
    expect(screen.getByText('공고1')).toBeInTheDocument();
    await waitFor(() => expect(listCalls().map((p) => new URL(p, 'http://x').searchParams.get('cursor'))).toEqual([null, 'next', 'next']));
  });

  it('정적 화면으로 만들지 않는다 — 정적이면 조건이 걸린 주소로 들어온 뒤 조건을 풀 수 없다', () => {
    expect(dynamic).toBe('force-dynamic');
  });
});
