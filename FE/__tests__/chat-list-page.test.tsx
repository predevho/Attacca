import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';

const push = vi.fn();
vi.mock('next/navigation', () => ({ useRouter: () => ({ push }) }));
const getBff = vi.fn();
const reloadPage = vi.fn();
vi.mock('@/lib/reloadPage', () => ({ reloadPage: () => reloadPage() }));
vi.mock('@/lib/api', () => ({ getBff: (p: string) => getBff(p) }));

import ChatListPage from '@/app/chat/page';

const room = (id: number, content = `메시지${id}`) => ({
  id, type: 'DIRECT', displayName: `방${id}`, members: [{ id: id + 100, nickname: `방${id}`, verified: false }], participantCount: 2,
  lastMessage: { content, senderId: id + 100, senderNickname: `방${id}`, createdAt: '2026-08-01T09:00:00' }, unreadCount: 0, lastMessageAt: null,
});
/** 커서는 `p쪽번호`로 만든다. */
const pageOf = (items: ReturnType<typeof room>[], number = 0, last = true) => ({ ok: true, status: 200, data: { items, nextCursor: last ? null : `p${number + 1}` } });

let rooms: (page: number) => Promise<unknown>;
let requests: number[];
let requestCount: () => Promise<unknown>;

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
  vi.clearAllMocks();
  requests = [];
  requestCount = async () => ({ ok: true, status: 200, data: { count: 0 } });
  rooms = async () => pageOf([room(1), room(2)]);
  getBff.mockImplementation((p: string) => {
    if (p === '/api/bff/me/identity') return Promise.resolve({ ok: true, status: 200, data: { id: 9, nickname: '나', role: 'USER', verified: false } });
    if (p === '/api/bff/chat/requests/count') return requestCount();
    const page = Number(new URL(p, 'http://x').searchParams.get('cursor')?.slice(1) ?? 0);
    requests.push(page);
    return rooms(page);
  });
  window.scrollTo = vi.fn() as never;
  scrolledTo(0);
  visibility('visible');
});
afterEach(() => { vi.useRealTimers(); });

function scrolledTo(y: number) { Object.defineProperty(window, 'scrollY', { value: y, configurable: true }); }
function visibility(value: string) { Object.defineProperty(document, 'visibilityState', { value, configurable: true }); }
const names = () => screen.queryAllByRole('link', { name: /^방/ }).map((link) => link.getAttribute('href')!.split('/')[2]).join(',');
const pass = (ms: number) => act(async () => { await vi.advanceTimersByTimeAsync(ms); });
const show = async () => { render(<ChatListPage />); await screen.findByRole('link', { name: /방1/ }); };

describe('채팅 목록', () => {
  it('방을 링크로 보이고 새 대화 화면으로 갈 수 있다', async () => {
    await show();
    expect(names()).toBe('1,2');
    expect(screen.getByRole('link', { name: '새 대화' })).toHaveAttribute('href', '/chat/new');
  });

  it('대화가 없으면 안내한다', async () => {
    rooms = async () => pageOf([]);
    render(<ChatListPage />);
    expect(await screen.findByText('아직 대화가 없습니다')).toBeInTheDocument();
  });

  it('첫 목록이 실패하면 그 자리에서 다시 읽는다', async () => {
    rooms = async () => ({ ok: false, status: 502, message: 'x' });
    render(<ChatListPage />);
    const retry = await screen.findByRole('button', { name: '다시 시도' });
    rooms = async () => pageOf([room(1)]);
    fireEvent.click(retry);
    expect(await screen.findByRole('link', { name: /방1/ })).toBeInTheDocument();
  });
});

describe('메시지 요청 알림', () => {
  const link = () => screen.queryByRole('link', { name: /^메시지 요청/ });

  it('받은 요청이 있을 때만 보이고, 새로 오면 나타난다', async () => {
    await show();
    expect(link()).not.toBeInTheDocument();
    requestCount = async () => ({ ok: true, status: 200, data: { count: 2 } });
    await pass(20_000);
    expect(link()).toHaveAccessibleName(/메시지 요청\s*2개/);
    expect(link()).toHaveAttribute('href', '/chat/requests');
  });

  it('먼저 보낸 요청의 늦은 답이 새 수를 덮지 않는다', async () => {
    let late!: (value: unknown) => void;
    requestCount = () => new Promise((resolve) => { late = resolve; });
    await show();
    await pass(0);
    requestCount = async () => ({ ok: true, status: 200, data: { count: 1 } });
    await pass(20_000);
    await act(async () => late({ ok: true, status: 200, data: { count: 0 } }));
    expect(link()).toBeInTheDocument();
  });

  it('읽지 못하면 마지막으로 안 수를 그대로 둔다', async () => {
    requestCount = async () => ({ ok: true, status: 200, data: { count: 100 } });
    await show();
    await pass(0);
    expect(link()).toHaveAccessibleName(/99\+개/);
    requestCount = async () => ({ ok: false, status: 502, message: null });
    await pass(20_000);
    expect(link()).toBeInTheDocument();
  });
});

describe('채팅 목록 새로 읽기', () => {
  it('20초마다 첫 쪽을 읽어 새 메시지를 반영하고 순서를 바꾼다', async () => {
    await show();
    rooms = async () => pageOf([room(2, '방금 온 말'), room(1)]);
    await pass(20_000);
    expect(screen.getByText('방금 온 말')).toBeInTheDocument();
    expect(names()).toBe('2,1');
    expect(requests).toEqual([0, 0]);
  });

  it('보고 있지 않으면 읽지 않고, 돌아오면 바로 읽는다', async () => {
    await show();
    visibility('hidden');
    await pass(60_000);
    expect(requests).toHaveLength(1);
    visibility('visible');
    await act(async () => { document.dispatchEvent(new Event('visibilitychange')); });
    expect(requests).toHaveLength(2);
  });

  it('인터넷이 다시 연결되면 읽는다', async () => {
    await show();
    await act(async () => { window.dispatchEvent(new Event('online')); });
    expect(requests).toHaveLength(2);
  });

  it('앞 요청이 끝나지 않았으면 겹쳐 보내지 않는다', async () => {
    await show();
    let finish: (value: unknown) => void = () => {};
    rooms = () => new Promise((resolve) => { finish = resolve; });
    await pass(60_000);
    expect(requests).toHaveLength(2);
    await act(async () => { finish(pageOf([room(1), room(2)])); });
    await pass(20_000);
    expect(requests).toHaveLength(3);
  });

  it('실패해도 보던 목록을 두고, 직접 눌렀을 때만 알린다', async () => {
    await show();
    rooms = async () => ({ ok: false, status: 502, message: 'x' });
    await pass(20_000);
    expect(names()).toBe('1,2');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: '새로고침' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('새로고침하지 못했습니다');
    expect(names()).toBe('1,2');
    rooms = async () => pageOf([room(1), room(2)]);
    fireEvent.click(screen.getByRole('button', { name: '새로고침' }));
    await pass(0);
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('로그인이 끝났으면 로그인 화면으로 보낸다', async () => {
    await show();
    rooms = async () => ({ ok: false, status: 401, message: 'x' });
    await pass(20_000);
    expect(push).toHaveBeenCalledWith('/login');
  });

  it('다른 계정으로 바뀌었으면 화면을 다시 연다', async () => {
    await show();
    rooms = async () => ({ ok: false, status: 409, message: 'x' });
    await pass(20_000);
    expect(reloadPage).toHaveBeenCalledOnce();
  });

  it('직접 새로고침하면 둘째 쪽 뒤에서 바뀐 것도 반영되게 첫 쪽부터 다시 시작한다', async () => {
    rooms = async (page) => (page === 0 ? pageOf([room(1), room(2)], 0, false) : pageOf([room(3)], 1));
    await show();
    await act(async () => { (globalThis as unknown as { __io: { trigger: () => void } }).__io.trigger(); });
    expect(names()).toBe('1,2,3');
    await pass(20_000);
    expect(names()).toBe('1,2,3');
    fireEvent.click(screen.getByRole('button', { name: '새로고침' }));
    await pass(0);
    expect(names()).toBe('1,2');
  });

  it('첫 목록부터 로그인이 끝나 있으면 로그인 화면으로 보낸다', async () => {
    rooms = async () => ({ ok: false, status: 401, message: 'x' });
    render(<ChatListPage />);
    await pass(0);
    expect(push).toHaveBeenCalledWith('/login');
  });

  it('화면을 떠나면 멈춘다', async () => {
    const { unmount } = render(<ChatListPage />);
    await screen.findByRole('link', { name: /방1/ });
    unmount();
    await pass(60_000);
    expect(requests).toHaveLength(1);
  });
});

describe('아래쪽을 읽는 중에 순서가 바뀔 때', () => {
  it('내용만 바꾸고 줄은 옮기지 않는다. 단추를 누르면 새 순서로 맨 위부터 보인다', async () => {
    await show();
    scrolledTo(500);
    rooms = async () => pageOf([room(3), room(2, '바뀐 말'), room(1)]);
    await pass(20_000);
    expect(names()).toBe('1,2');
    expect(screen.getByText('바뀐 말')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: '새 대화 보기' }));
    expect(names()).toBe('3,2,1');
    expect(window.scrollTo).toHaveBeenCalledWith({ top: 0 });
    expect(screen.getByRole('list', { name: '대화 목록' })).toHaveFocus();
    expect(screen.queryByRole('button', { name: '새 대화 보기' })).not.toBeInTheDocument();
  });

  it('순서가 그대로면 단추를 보이지 않는다', async () => {
    await show();
    scrolledTo(500);
    await pass(20_000);
    expect(screen.queryByRole('button', { name: '새 대화 보기' })).not.toBeInTheDocument();
  });
});
