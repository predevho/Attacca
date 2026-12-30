import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { act, render, screen, fireEvent, waitFor } from '@testing-library/react';

const push = vi.fn();
vi.mock('next/navigation', () => ({ useRouter: () => ({ push }), useParams: () => ({ id: '3' }) }));
const getBff = vi.fn(); const postBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (...a: unknown[]) => getBff(...a), postBff: (...a: unknown[]) => postBff(...a) }));

// stompClient 목: connect/subscribeRoom/disconnect 캡처. onMessage를 테스트가 트리거할 수 있게 보관.
let capturedOnMessage: ((m: unknown) => void) | null = null;
const disconnect = vi.fn();
type Handlers = { onConnect?: () => void; onError?: () => void; onStopped?: (status: number) => void };
const connect = vi.fn((h?: Handlers) => { h?.onConnect?.(); });
const subscribeRoom = vi.fn((_id: number, onMessage: (m: unknown) => void) => { capturedOnMessage = onMessage; return () => {}; });
vi.mock('@/lib/chat/stompClient', () => ({
  createChatSocket: () => ({ connect, subscribeRoom, disconnect }),
}));

import { clearOutboxes, outboxFor } from '@/lib/chat/outbox';
import ChatRoomPage from '@/app/chat/[id]/page';

const detail = { id: 3, type: 'DIRECT', title: null, participants: [{ id: 2, nickname: '홍길동', verified: false, online: true }], createdAt: '' };
const history = { items: [{ id: 10, roomId: 3, sender: { id: 2, nickname: '홍길동', verified: false }, content: '안녕', createdAt: '2026-08-01T09:00:00', clientMessageId: null }], nextCursor: null };
/** 서버에 저장됐지만 처음 이력에는 없던 메시지. `after` 조회로 받는다. */
let later: { id: number; content: string }[] = [];

function mockOk(meId = 9) {
  getBff.mockImplementation((p: string) => {
    if (p.startsWith('/api/bff/me/identity')) return Promise.resolve({ ok: true, data: { id: meId, nickname: 'Me', role: 'USER', verified: false } });
    if (p === '/api/bff/chat/rooms/3') return Promise.resolve({ ok: true, data: detail });
    const after = /after=(\d+)/.exec(p);
    if (after) return Promise.resolve({ ok: true, data: { items: later.filter((m) => m.id > Number(after[1])), nextCursor: null } });
    if (p.startsWith('/api/bff/chat/rooms/3/messages')) return Promise.resolve({ ok: true, data: history });
    return Promise.resolve({ ok: false, message: 'x' });
  });
}

beforeEach(() => {
  push.mockReset(); getBff.mockReset(); postBff.mockReset();
  disconnect.mockClear(); connect.mockClear(); subscribeRoom.mockClear();
  capturedOnMessage = null; later = []; clearOutboxes();
  postBff.mockResolvedValue({ ok: true, data: null });
});

describe('ChatRoomPage', () => {
  it('이력 렌더 + 구독', async () => {
    mockOk();
    render(<ChatRoomPage />);
    expect(await screen.findByText('안녕')).toBeInTheDocument();
    expect(subscribeRoom).toHaveBeenCalledWith(3, expect.any(Function));
  });
  it('모바일 방 화면은 동적 viewport와 명확한 뒤로가기 이름을 사용', async () => {
    mockOk();
    render(<ChatRoomPage />);
    expect(await screen.findByRole('link', { name: /채팅/ })).toHaveAttribute('href', '/chat');
    expect(screen.getByRole('main')).toHaveClass('h-[calc(100dvh-3.5rem)]', 'min-h-0');
  });

  it('수신 메시지를 append', async () => {
    mockOk();
    render(<ChatRoomPage />);
    await screen.findByText('안녕');
    capturedOnMessage?.({ id: 11, roomId: 3, sender: { id: 2, nickname: '홍길동', verified: false }, content: '반가워', createdAt: '2026-08-01T09:06:00', clientMessageId: null });
    expect(await screen.findByText('반가워')).toBeInTheDocument();
  });

  it('이력 로드 후 읽음 처리', async () => {
    mockOk();
    render(<ChatRoomPage />);
    await screen.findByText('안녕');
    // 공용 목은 스스로 알리지 않으므로, 대화의 끝이 화면에 들어온 상황을 만든다.
    // 메시지가 그려진 뒤 관찰이 붙기까지 틈이 있어, 붙을 때까지 되풀이한다.
    await waitFor(() => {
      (globalThis as unknown as { __io: { trigger: () => void } }).__io.trigger();
      expect(postBff).toHaveBeenCalledWith('/api/bff/chat/rooms/3/read', { lastReadMessageId: 10 }, 9);
    });
  });

  it('DIRECT 헤더는 본인을 제외한 참여자만 표시', async () => {
    getBff.mockImplementation((p: string) => {
      if (p.startsWith('/api/bff/me/identity')) return Promise.resolve({ ok: true, data: { id: 9, nickname: '나', role: 'USER', verified: false } });
      if (p === '/api/bff/chat/rooms/3') return Promise.resolve({ ok: true, data: { ...detail, participants: [
        { id: 2, nickname: '홍길동', verified: false, online: true },
        { id: 9, nickname: '나', verified: false, online: true },
      ] } });
      if (p.includes('after=')) return Promise.resolve({ ok: true, data: { items: [], nextCursor: null } });
      if (p.startsWith('/api/bff/chat/rooms/3/messages')) return Promise.resolve({ ok: true, data: history });
      return Promise.resolve({ ok: false, message: 'x' });
    });
    render(<ChatRoomPage />);
    const h = await screen.findByRole('heading', { level: 1, name: '홍길동' });
    expect(h).not.toHaveTextContent('나');
  });

  it('상세 실패 시 안내', async () => {
    getBff.mockImplementation((p: string) => {
      if (p.startsWith('/api/bff/me/identity')) return Promise.resolve({ ok: true, data: { id: 9, nickname: 'Me', role: 'USER', verified: false } });
      return Promise.resolve({ ok: false, status: 404, message: 'not found' });
    });
    render(<ChatRoomPage />);
    expect(await screen.findByText('없거나 접근할 수 없는 방입니다.')).toBeInTheDocument();
  });
});

describe('ChatRoomPage 읽음 처리: 화면에서 실제로 본 메시지만 읽음으로 보낸다', () => {
  const READ = '/api/bff/chat/rooms/3/read';
  const readIds = () => postBff.mock.calls.filter(([p]) => p === READ).map(([, b]) => b.lastReadMessageId);
  const message = (id: number, content: string) => (
    { id, roomId: 3, sender: { id: 2, nickname: '홍길동', verified: false }, content, createdAt: '2026-08-01T09:06:00', clientMessageId: null }
  );

  let visibility: DocumentVisibilityState = 'visible';
  function setVisibility(next: DocumentVisibilityState) {
    visibility = next;
    act(() => { document.dispatchEvent(new Event('visibilitychange')); });
  }

  // 브라우저처럼 관찰을 시작하면 현재 상태를 한 번 알려주고, 이후 바뀔 때마다 알려준다.
  let endVisible = true;
  let observers: FakeObserver[] = [];
  class FakeObserver {
    private active = false;
    constructor(private callback: IntersectionObserverCallback) { observers.push(this); }
    observe() { this.active = true; queueMicrotask(() => this.notify()); }
    unobserve() { this.active = false; }
    disconnect() { this.active = false; }
    notify() {
      if (!this.active) return;
      this.callback([{ isIntersecting: endVisible } as IntersectionObserverEntry], this as unknown as IntersectionObserver);
    }
  }
  /** 대화의 끝이 화면에 보이는지 바꾼다. 스크롤, 창 크기, 메뉴 펼침이 모두 여기로 모인다. */
  function setEndVisible(next: boolean) {
    endVisible = next;
    act(() => { observers.forEach((o) => o.notify()); });
  }
  const settle = () => new Promise((resolve) => setTimeout(resolve, 0));

  async function open() {
    mockOk();
    const view = render(<ChatRoomPage />);
    await screen.findByText('안녕');
    await waitFor(() => expect(capturedOnMessage).not.toBeNull());
    await settle();
    return view;
  }
  /** 실시간으로 받고, 그 앞에 빠진 것이 없는지 확인하는 조회까지 끝낸다. */
  async function receive(id: number, content: string) {
    later.push(message(id, content));
    act(() => { capturedOnMessage?.(message(id, content)); });
    await screen.findByText(content);
    await act(() => new Promise((resolve) => setTimeout(resolve, 350)));
  }

  beforeEach(() => {
    visibility = 'visible';
    endVisible = true;
    observers = [];
    vi.stubGlobal('IntersectionObserver', FakeObserver);
    vi.spyOn(document, 'visibilityState', 'get').mockImplementation(() => visibility);
  });
  afterEach(() => { vi.restoreAllMocks(); vi.unstubAllGlobals(); });

  it('다른 탭을 보는 동안 방이 열리면 읽음을 보내지 않고, 돌아오면 보낸다', async () => {
    visibility = 'hidden';
    await open();
    expect(readIds()).toEqual([]);

    setVisibility('visible');
    expect(readIds()).toEqual([10]);
  });

  it('다른 탭을 보는 동안 온 메시지는 돌아왔을 때 마지막 것으로 한 번만 보낸다', async () => {
    await open();
    setVisibility('hidden');
    await receive(11, '첫째');
    await receive(12, '둘째');
    expect(readIds()).toEqual([10]);

    setVisibility('visible');
    expect(readIds()).toEqual([10, 12]);
  });

  it('대화의 끝을 보고 있을 때 온 메시지는 바로 읽음으로 보낸다', async () => {
    await open();
    await receive(11, '반가워');
    expect(readIds()).toEqual([10, 11]);
  });

  it('앞에 빠진 메시지가 있을 수 있으면, 채우기 전에는 읽음으로 보내지 않는다', async () => {
    await open();
    getBff.mockImplementation(() => Promise.resolve({ ok: false, status: 503, message: '점검' }));
    await receive(12, '나중에 온 것');
    expect(readIds()).toEqual([10]);
  });

  it('대화의 끝이 화면 밖일 때 온 메시지는 끝이 보여야 읽음으로 보낸다', async () => {
    await open();
    setEndVisible(false);
    await receive(11, '반가워');
    expect(readIds()).toEqual([10]);

    setEndVisible(true);
    expect(readIds()).toEqual([10, 11]);
  });

  it('대화의 끝이 화면 밖이면 탭으로 돌아와도 읽음으로 보내지 않는다', async () => {
    await open();
    setEndVisible(false);
    setVisibility('hidden');
    await receive(11, '반가워');
    setVisibility('visible');
    expect(readIds()).toEqual([10]);
  });

  it('같은 메시지는 스크롤하거나 탭을 오가도 다시 보내지 않는다', async () => {
    await open();
    setEndVisible(false);
    setEndVisible(true);
    setVisibility('hidden');
    setVisibility('visible');
    expect(readIds()).toEqual([10]);
  });

  it('인터넷이 끊겨 실패했으면 다시 연결됐을 때 보낸다', async () => {
    postBff.mockResolvedValueOnce({ ok: false, message: '서버에 연결할 수 없습니다.' });
    await open();
    expect(readIds()).toEqual([10]);

    act(() => { window.dispatchEvent(new Event('online')); });
    expect(readIds()).toEqual([10, 10]);
  });

  it('지난 대화를 못 불러오면 다시 시도하게 하고, 새 메시지를 받지도 읽음을 보내지도 않는다', async () => {
    mockOk();
    const ok = getBff.getMockImplementation()!;
    getBff.mockImplementation((p: string) => (
      p.includes('/messages') ? Promise.resolve({ ok: false, status: 503, message: '서버 오류' }) : ok(p)));
    render(<ChatRoomPage />);
    expect(await screen.findByRole('button', { name: '다시 시도' })).toBeInTheDocument();
    expect(subscribeRoom).not.toHaveBeenCalled();
    expect(readIds()).toEqual([]);
  });

  it('방 조회가 서버 오류면 없는 방이라고 하지 않고 다시 시도하게 한다', async () => {
    mockOk();
    const ok = getBff.getMockImplementation()!;
    getBff.mockImplementation((p: string) => (
      p === '/api/bff/chat/rooms/3' ? Promise.resolve({ ok: false, status: 503, message: '서버 오류' }) : ok(p)));
    render(<ChatRoomPage />);
    expect(await screen.findByRole('button', { name: '다시 시도' })).toBeInTheDocument();
    expect(screen.queryByText('없거나 접근할 수 없는 방입니다.')).not.toBeInTheDocument();
  });

  it('읽음 전송이 실패하면 다음에 화면을 볼 때 다시 보낸다', async () => {
    postBff.mockResolvedValueOnce({ ok: false, message: '실패' });
    await open();
    expect(readIds()).toEqual([10]);
    await new Promise((resolve) => setTimeout(resolve, 0)); // 실패 응답이 반영될 때까지

    setVisibility('hidden');
    setVisibility('visible');
    expect(readIds()).toEqual([10, 10]);
  });

  it('서버 오류로 실패하면 계속 보고 있는 동안 스스로 다시 보내고, 떠나면 그만둔다', async () => {
    postBff.mockResolvedValue({ ok: false, status: 503, message: '점검' });
    const { unmount } = await open();
    expect(readIds()).toEqual([10]);
    vi.useFakeTimers({ shouldAdvanceTime: true });
    setVisibility('hidden');
    setVisibility('visible'); // 가짜 시계에서 다시 실패하게 한다
    await act(() => vi.advanceTimersByTimeAsync(11_000));
    const tried = readIds().length;
    expect(tried).toBeGreaterThanOrEqual(3);
    unmount();
    await vi.advanceTimersByTimeAsync(120_000);
    expect(readIds()).toHaveLength(tried);
    vi.useRealTimers();
  });

  it('방을 나간 뒤에는 탭으로 돌아와도 읽음을 보내지 않는다', async () => {
    visibility = 'hidden';
    const { unmount } = await open();
    unmount();
    setVisibility('visible');
    expect(readIds()).toEqual([]);
  });
});

describe('ChatRoomPage 보내기와 끊김', () => {
  const MESSAGES = '/api/bff/chat/rooms/3/messages';
  const mine = (id: number, body: { clientMessageId: string; content: string }) => (
    { id, roomId: 3, sender: { id: 9, nickname: 'Me', verified: false }, createdAt: '2026-08-01T09:06:00', ...body });
  const sent = () => postBff.mock.calls.filter(([p]) => p === MESSAGES);

  async function open() {
    mockOk();
    const view = render(<ChatRoomPage />);
    await screen.findByText('안녕');
    return view;
  }
  function type(content: string) {
    fireEvent.change(screen.getByLabelText('메시지 입력'), { target: { value: content } });
    fireEvent.click(screen.getByRole('button', { name: '전송' }));
  }

  it('보내는 동안 바로 보여주고, 저장되면 시각을 보여준다', async () => {
    await open();
    let answer!: (r: unknown) => void;
    postBff.mockImplementation(() => new Promise((resolve) => { answer = resolve; }));
    type('테스트');
    expect(screen.getByText('보내는 중')).toBeInTheDocument();
    expect(sent()[0]).toEqual([MESSAGES, { clientMessageId: expect.any(String), content: '테스트' }, 9, expect.any(AbortSignal)]);

    await act(async () => answer({ ok: true, data: mine(11, sent()[0][1]) }));
    expect(screen.getAllByText('테스트')).toHaveLength(1);
    expect(screen.queryByText('보내는 중')).not.toBeInTheDocument();
  });

  it('실패하면 같은 번호로 다시 보내거나 지울 수 있다', async () => {
    await open();
    postBff.mockResolvedValue({ ok: false, message: '실패' });
    type('테스트');
    fireEvent.click(await screen.findByRole('button', { name: '다시 보내기' }));
    await screen.findByRole('button', { name: '화면에서 지우기' });
    expect(sent()).toHaveLength(2);
    expect(sent()[1][1]).toEqual(sent()[0][1]);
    fireEvent.click(screen.getByRole('button', { name: '화면에서 지우기' }));
    expect(screen.queryByText('테스트')).not.toBeInTheDocument();
  });

  it('실시간으로 먼저 돌아온 뒤 전송의 답이 실패해도 보낸 것으로 둔다', async () => {
    await open();
    let answer!: (r: unknown) => void;
    postBff.mockImplementation(() => new Promise((resolve) => { answer = resolve; }));
    type('테스트');
    act(() => capturedOnMessage?.(mine(11, sent()[0][1])));
    await act(async () => answer({ ok: false, message: '끊김' }));
    expect(screen.getAllByText('테스트')).toHaveLength(1);
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('화면을 나갔다 와도 실패한 메시지가 남아 있다', async () => {
    const { unmount } = await open();
    postBff.mockResolvedValue({ ok: false, message: '실패' });
    type('테스트');
    await screen.findByRole('button', { name: '다시 보내기' });
    unmount();
    await open();
    expect(screen.getByRole('button', { name: '다시 보내기' })).toBeInTheDocument();
  });

  it('돌아와 불러오는 중에 앞서 보낸 것이 거절되면, 늦은 이력이 와도 다시 연결하지 않는다', async () => {
    const { unmount } = await open();
    let reject!: (r: unknown) => void;
    postBff.mockImplementation(() => new Promise((resolve) => { reject = resolve; }));
    type('테스트');
    unmount();
    connect.mockClear();
    const ok = getBff.getMockImplementation()!;
    let loadHistory!: () => void;
    getBff.mockImplementation((p: string) => (p === MESSAGES
      ? new Promise((resolve) => { loadHistory = () => resolve({ ok: true, data: history }); }) : ok(p)));
    render(<ChatRoomPage />);
    await waitFor(() => expect(loadHistory).toBeDefined());
    await act(async () => reject({ ok: false, status: 403, message: '없음' }));
    await act(async () => loadHistory());
    expect(screen.getByText('없거나 접근할 수 없는 방입니다.')).toBeInTheDocument();
    expect(connect).not.toHaveBeenCalled();
  });

  it('이전 메시지에서 저장된 것을 찾으면 확인하지 못한 말풍선을 지운다', async () => {
    mockOk();
    const ok = getBff.getMockImplementation()!;
    getBff.mockImplementation((p: string) => {
      if (p === MESSAGES) return Promise.resolve({ ok: true, data: { ...history, nextCursor: 10 } });
      if (p.includes('cursor=10')) return Promise.resolve({ ok: true, data: { items: [mine(5, sent()[0][1])], nextCursor: null } });
      return ok(p);
    });
    render(<ChatRoomPage />);
    await screen.findByText('안녕');
    postBff.mockResolvedValue({ ok: false, message: '끊김' });
    type('테스트');
    await screen.findByText('전송을 확인하지 못했습니다');
    fireEvent.click(screen.getByRole('button', { name: '이전 메시지 더 보기' }));
    await waitFor(() => expect(screen.queryByText('전송을 확인하지 못했습니다')).not.toBeInTheDocument());
    expect(screen.getAllByText('테스트')).toHaveLength(1);
  });

  it('화면을 떠난 뒤 늦게 온 이전 메시지가 다음에 로그인한 회원의 글을 지우지 않는다', async () => {
    mockOk();
    const ok = getBff.getMockImplementation()!;
    let loadOlder!: () => void;
    getBff.mockImplementation((p: string) => {
      if (p === MESSAGES) return Promise.resolve({ ok: true, data: { ...history, nextCursor: 10 } });
      if (p.includes('cursor=10')) return new Promise((resolve) => { loadOlder = () => resolve({ ok: true, data: { items: [], nextCursor: null } }); });
      return ok(p);
    });
    const { unmount } = render(<ChatRoomPage />);
    fireEvent.click(await screen.findByRole('button', { name: '이전 메시지 더 보기' }));
    unmount();
    clearOutboxes();
    postBff.mockImplementation(() => new Promise(() => {}));
    outboxFor(8, 3).send('새 회원의 글');
    await act(async () => loadOlder());
    const onChange = vi.fn();
    outboxFor(8, 3).listen({ onChange, onSaved: vi.fn(), onStopped: vi.fn() });
    expect(onChange).toHaveBeenCalledWith([expect.objectContaining({ content: '새 회원의 글' })]);
  });

  it('연결된 뒤 그동안 빠진 메시지를 채운다', async () => {
    later = [{ ...history.items[0], id: 11, content: '끊긴 동안 온 것' }];
    await open();
    expect(await screen.findByText('끊긴 동안 온 것')).toBeInTheDocument();
    expect(getBff).toHaveBeenCalledWith(`${MESSAGES}?after=10&size=50`, 9, expect.any(AbortSignal));
  });

  it('연결이 끊겨도 보낼 수 있고, 2초 넘게 이어질 때만 알린다', async () => {
    await open();
    vi.useFakeTimers();
    const handlers = connect.mock.calls[0][0]!;
    const notice = () => screen.queryByText(/실시간 연결이 끊겨/);
    act(() => { handlers.onError?.(); vi.advanceTimersByTime(1500); });
    expect(notice()).not.toBeInTheDocument();
    act(() => { handlers.onError?.(); vi.advanceTimersByTime(600); });
    expect(notice()).toBeInTheDocument();
    expect(screen.getByLabelText('메시지 입력')).toBeEnabled();
    act(() => handlers.onConnect?.());
    expect(notice()).not.toBeInTheDocument();
    vi.useRealTimers();
  });

  it('다른 계정으로 바뀌었으면 대화를 감추고, 로그인이 끝났으면 로그인 화면으로 간다', async () => {
    const { unmount } = await open();
    act(() => connect.mock.calls[0][0]?.onStopped?.(401));
    expect(push).toHaveBeenCalledWith('/login');
    unmount();

    await open();
    postBff.mockResolvedValue({ ok: false, status: 409, message: '다른 계정' });
    type('테스트');
    expect(await screen.findByText(/다른 계정으로 로그인했습니다/)).toBeInTheDocument();
    expect(screen.queryByText('안녕')).not.toBeInTheDocument();
  });
});
