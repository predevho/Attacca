import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const router = { push: vi.fn(), replace: vi.fn(), back: vi.fn() };
vi.mock('next/navigation', () => ({ useRouter: () => router, useParams: () => ({ id: '3' }) }));
const reloadPage = vi.fn();
vi.mock('@/lib/reloadPage', () => ({ reloadPage: () => reloadPage() }));
const api = vi.hoisted(() => ({ getBff: vi.fn(), postBff: vi.fn(), putBff: vi.fn(), deleteBff: vi.fn() }));
vi.mock('@/lib/api', () => api);
let receive: ((message: unknown) => void) | null = null;
vi.mock('@/lib/chat/stompClient', () => ({
  createChatSocket: () => ({
    connect: (handlers: { onConnect: () => void }) => handlers.onConnect(),
    subscribeRoom: (_id: number, onMessage: (message: unknown) => void) => { receive = onMessage; },
    disconnect: vi.fn(),
  }),
}));

import ChatRoomPage from '@/app/chat/[id]/page';
import ChatRequestsPage from '@/app/chat/requests/page';
import { clearOutboxes } from '@/lib/chat/outbox';
import type { RoomPhase } from '@/lib/chat/types';

const ROOM = '/api/bff/chat/rooms/3';
const ok = (data: unknown = null) => ({ ok: true, status: 200, data, message: null });
const failed = (status: number, message: string | null = null) => ({ ok: false, status, message });
const message = (id: number, senderId: number, content: string, clientMessageId: string | null = null) => (
  { id, roomId: 3, sender: { id: senderId, nickname: senderId === 9 ? '나' : '한지오', verified: false }, content, createdAt: '2026-12-30T09:00:00', clientMessageId });

let phase: RoomPhase;
let blockedByMe: boolean;
let readable: boolean;
let history: ReturnType<typeof message>[];
let requests: () => unknown;
let invitations: () => unknown;

beforeEach(() => {
  vi.clearAllMocks();
  clearOutboxes();
  (globalThis as unknown as { __io: { reset(): void } }).__io.reset();
  phase = 'OPEN'; blockedByMe = false; readable = true; history = [message(10, 2, '안녕하세요')]; receive = null;
  requests = () => ok({ items: [], nextCursor: null });
  invitations = () => ok({ items: [], nextCursor: null });
  api.getBff.mockImplementation(async (path: string) => {
    if (path === '/api/bff/me/identity') return ok({ id: 9, nickname: '나', role: 'USER', verified: false });
    if (path === ROOM) {
      if (!readable) return failed(502);
      return ok({ id: 3, type: 'DIRECT', title: null, createdAt: '', phase, blockedByMe, invited: [],
        participants: [{ id: 9, nickname: '나', verified: false, online: false }, { id: 2, nickname: '한지오', verified: false, online: false }] });
    }
    if (path.startsWith('/api/bff/chat/requests')) return requests();
    if (path.startsWith('/api/bff/chat/invitations')) return invitations();
    return ok({ items: path.includes('after=') ? [] : history, nextCursor: null });
  });
  api.postBff.mockResolvedValue(ok());
  vi.spyOn(window, 'confirm').mockReturnValue(true);
});

const input = () => screen.queryByRole('textbox', { name: '메시지 입력' });
const button = (name: string) => screen.getByRole('button', { name });
function write(content: string) {
  fireEvent.change(input()!, { target: { value: content } });
  fireEvent.click(button('전송'));
}

describe('받은 메시지 요청', () => {
  beforeEach(() => { phase = 'REQUESTED'; });

  it('입력창 대신 답할 수 있는 단추를 보이고, 수락하면 입력창이 나온다', async () => {
    render(<ChatRoomPage />);
    fireEvent.click(await screen.findByRole('button', { name: '수락' }));
    expect(input()).not.toBeInTheDocument();
    phase = 'OPEN';
    await waitFor(() => expect(input()).toBeEnabled());
    expect(api.postBff).toHaveBeenCalledWith(`${ROOM}/accept`, undefined, 9);
    expect(screen.queryByRole('button', { name: '거절' })).not.toBeInTheDocument();
  });

  it('거절하면 채팅 목록으로 돌아간다', async () => {
    render(<ChatRoomPage />);
    fireEvent.click(await screen.findByRole('button', { name: '거절' }));
    await waitFor(() => expect(router.replace).toHaveBeenCalledExactlyOnceWith('/chat'));
    expect(api.postBff).toHaveBeenCalledWith(`${ROOM}/decline`, undefined, 9);
  });

  it('차단하면 확인받고 차단 해제만 남긴다', async () => {
    api.putBff.mockImplementation(async () => { blockedByMe = true; phase = 'DECLINED'; return ok({ blocked: true }); });
    render(<ChatRoomPage />);
    await screen.findByRole('button', { name: '수락' });
    fireEvent.click(screen.getAllByRole('button', { name: '차단' }).at(-1)!);
    expect(await screen.findByText(/차단한 회원입니다/)).toBeInTheDocument();
    expect(window.confirm).toHaveBeenCalledWith(expect.stringContaining('1:1 메시지'));
    expect(api.putBff).toHaveBeenCalledExactlyOnceWith('/api/bff/members/2/block', undefined, 9);
    expect(screen.queryByRole('button', { name: '수락' })).not.toBeInTheDocument();
  });

  it('바꾼 뒤 방을 다시 읽지 못해도 바뀐 것을 보이고, 다시 확인할 수 있다', async () => {
    api.putBff.mockImplementation(async () => { blockedByMe = true; readable = false; return ok({ blocked: true }); });
    render(<ChatRoomPage />);
    await screen.findByRole('button', { name: '수락' });
    fireEvent.click(screen.getAllByRole('button', { name: '차단' }).at(-1)!);
    expect(await screen.findByRole('alert')).toHaveTextContent('상태를 확인하지 못했습니다');
    expect(screen.getByText(/차단한 회원입니다/)).toBeInTheDocument();
    readable = true;
    fireEvent.click(button('다시 확인'));
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument());
  });

  it('답하지 못하면 이유를 알리고 다시 할 수 있다', async () => {
    api.postBff.mockResolvedValue(failed(422, '지금은 이 회원에게 메시지를 보낼 수 없습니다.'));
    render(<ChatRoomPage />);
    fireEvent.click(await screen.findByRole('button', { name: '거절' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('지금은 이 회원에게');
    expect(router.replace).not.toHaveBeenCalled();
    expect(button('수락')).toBeEnabled();
  });

  it('다른 계정으로 바뀌었으면 화면을 다시 연다', async () => {
    api.postBff.mockResolvedValue(failed(409));
    render(<ChatRoomPage />);
    fireEvent.click(await screen.findByRole('button', { name: '수락' }));
    await waitFor(() => expect(reloadPage).toHaveBeenCalledOnce());
  });

  it('거절했던 요청은 수락만 할 수 있다', async () => {
    phase = 'DECLINED';
    render(<ChatRoomPage />);
    expect(await screen.findByText(/거절한 요청입니다/)).toBeInTheDocument();
    expect(button('수락')).toBeEnabled();
    expect(screen.queryByRole('button', { name: '거절' })).not.toBeInTheDocument();
  });
});

describe('보낸 메시지 요청', () => {
  it('첫 메시지가 저장되면 수락을 기다린다고 알린다. 그 전에는 다음 것을 보내지 않는다', async () => {
    phase = 'NEW'; history = [];
    let answer!: (result: unknown) => void;
    api.postBff.mockImplementation(() => new Promise((resolve) => { answer = resolve; }));
    render(<ChatRoomPage />);
    await waitFor(() => expect(input()).toBeEnabled());
    write('안녕하세요');
    expect(button('전송')).toBeDisabled();
    write('한 통 더');
    const sends = () => api.postBff.mock.calls.filter(([path]) => path === `${ROOM}/messages`);
    expect(sends()).toHaveLength(1);
    expect(input()).toHaveValue('한 통 더');

    phase = 'WAITING';
    await act(async () => answer(ok(message(11, 9, '안녕하세요', sends()[0][1].clientMessageId))));
    expect(await screen.findByText(/상대가 수락하면/)).toBeInTheDocument();
    expect(input()).not.toBeInTheDocument();
  });

  it('기다리는 동안 쓰던 말은 입력창이 다시 나오면 그대로 있다', async () => {
    phase = 'NEW'; history = [];
    render(<ChatRoomPage />);
    await waitFor(() => expect(input()).toBeEnabled());
    fireEvent.change(input()!, { target: { value: '쓰던 말' } });
    phase = 'REQUESTED';
    act(() => receive!(message(12, 2, '먼저 연락드려요')));
    fireEvent.click(await screen.findByRole('button', { name: '수락' }));
    phase = 'OPEN';
    await waitFor(() => expect(input()).toHaveValue('쓰던 말'));
  });

  it('기다리는 사이 상대가 답하면 입력창이 열린다', async () => {
    phase = 'WAITING';
    render(<ChatRoomPage />);
    await screen.findByText(/상대가 수락하면/);
    phase = 'OPEN';
    act(() => receive!(message(12, 2, '반갑습니다')));
    await waitFor(() => expect(input()).toBeEnabled());
  });

  it('화면으로 돌아오면 수락했는지 다시 본다', async () => {
    phase = 'WAITING';
    render(<ChatRoomPage />);
    await screen.findByText(/상대가 수락하면/);
    phase = 'OPEN';
    act(() => { document.dispatchEvent(new Event('visibilitychange')); });
    await waitFor(() => expect(input()).toBeEnabled());
  });

  it('대화하던 상대에게 보낼 수 없게 되면 이유를 그 메시지에 보인다', async () => {
    render(<ChatRoomPage />);
    await waitFor(() => expect(input()).toBeEnabled());
    api.postBff.mockResolvedValue(failed(422, '지금은 이 회원에게 메시지를 보낼 수 없습니다.'));
    write('안녕');
    expect(await screen.findByRole('alert')).toHaveTextContent('지금은 이 회원에게 메시지를 보낼 수 없습니다.');
    expect(screen.queryByText(/차단한 회원/)).not.toBeInTheDocument();
  });
});

describe('대화창에서 차단 풀기', () => {
  it('메뉴에서 차단하고 풀 수 있다', async () => {
    blockedByMe = true;
    api.deleteBff.mockImplementation(async () => { blockedByMe = false; return ok({ blocked: false }); });
    render(<ChatRoomPage />);
    fireEvent.click(await screen.findByRole('button', { name: '대화 메뉴' }));
    fireEvent.click(screen.getAllByRole('button', { name: '차단 해제' })[0]);
    await waitFor(() => expect(input()).toBeEnabled());
    expect(api.deleteBff).toHaveBeenCalledExactlyOnceWith('/api/bff/members/2/block', 9);
    expect(window.confirm).not.toHaveBeenCalled();
  });
});

describe('메시지 요청함', () => {
  const request = (id: number, nickname: string) => ({
    id, type: 'DIRECT', displayName: nickname, members: [{ id: id + 100, nickname, verified: false }], participantCount: 2,
    lastMessage: { content: '안녕하세요', senderId: id + 100, senderNickname: nickname, createdAt: '2026-12-30T09:00:00' },
    unreadCount: 1, lastMessageAt: '2026-12-30T09:00:00', phase: 'REQUESTED' });

  it('요청을 방 링크로 보인다', async () => {
    requests = () => ok({ items: [request(3, '한지오')], nextCursor: null });
    render(<ChatRequestsPage />);
    expect(await screen.findByRole('link', { name: /한지오/ })).toHaveAttribute('href', '/chat/3');
    expect(api.getBff).toHaveBeenCalledWith('/api/bff/chat/requests', 9);
  });

  const invitation = (id: number, title: string | null) => ({
    id, roomId: id + 40, title, members: [{ id: 2, nickname: '한지오', verified: false }, { id: 4, nickname: '정이안', verified: false }],
    participantCount: 2, inviter: { id: 2, nickname: '한지오', verified: false }, createdAt: '2026-12-30T09:00:00' });

  it('단체방 초대를 수락하면 그 방으로 간다', async () => {
    invitations = () => ok({ items: [invitation(1, null)], nextCursor: null });
    render(<ChatRequestsPage />);
    fireEvent.click(await screen.findByRole('button', { name: '한지오, 정이안 초대 수락' }));
    await waitFor(() => expect(router.push).toHaveBeenCalledExactlyOnceWith('/chat/41'));
    expect(api.postBff).toHaveBeenCalledExactlyOnceWith('/api/bff/chat/rooms/41/invitations/1/accept', undefined, 9);
  });

  it('거절하면 그 줄만 사라진다', async () => {
    invitations = () => ok({ items: [invitation(1, '합주'), invitation(2, '앙상블')], nextCursor: null });
    render(<ChatRequestsPage />);
    fireEvent.click(await screen.findByRole('button', { name: '합주 초대 거절' }));
    expect(await screen.findByText(/초대를 거절했습니다/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '합주 초대 거절' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: '앙상블 초대 거절' })).toBeEnabled();
  });

  it.each([[422, false], [502, true]])('%i로 답하지 못하면 줄이 남아 있는지는 %s다', async (status, stays) => {
    invitations = () => ok({ items: [invitation(1, '합주')], nextCursor: null });
    api.postBff.mockResolvedValue(failed(status));
    render(<ChatRequestsPage />);
    fireEvent.click(await screen.findByRole('button', { name: '합주 초대 수락' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('답하지 못했습니다');
    expect(screen.queryByRole('button', { name: '합주 초대 수락' }) !== null).toBe(stays);
    expect(router.push).not.toHaveBeenCalled();
  });

  it('비었으면 안내하고, 읽지 못한 것은 비었다고 하지 않는다', async () => {
    const empty = render(<ChatRequestsPage />);
    expect(await screen.findByText('받은 요청이 없습니다')).toBeInTheDocument();
    empty.unmount();
    requests = () => failed(502);
    render(<ChatRequestsPage />);
    expect(await screen.findByRole('button', { name: '다시 시도' })).toBeInTheDocument();
    expect(screen.queryByText('받은 요청이 없습니다')).not.toBeInTheDocument();
  });

  it('로그인이 끝났으면 로그인 화면으로, 계정이 바뀌었으면 다시 연다', async () => {
    requests = () => failed(401);
    const ended = render(<ChatRequestsPage />);
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(expect.stringMatching(/^\/login/)));
    ended.unmount();
    requests = () => failed(409);
    render(<ChatRequestsPage />);
    await waitFor(() => expect(reloadPage).toHaveBeenCalledOnce());
  });
});
