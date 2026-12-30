import { describe, it, expect, vi, beforeEach } from 'vitest';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';

const push = vi.fn();
vi.mock('next/navigation', () => ({ useRouter: () => ({ push }) }));
const getBff = vi.fn(); const postBff = vi.fn(); const putBff = vi.fn();
vi.mock('@/lib/api', () => ({
  getBff: (...a: unknown[]) => getBff(...a), peekBff: (...a: unknown[]) => getBff(...a), postBff: (...a: unknown[]) => postBff(...a), putBff: (...a: unknown[]) => putBff(...a),
}));

import NotificationsPage from '@/app/notifications/page';
import NotificationSettingsPage from '@/app/notifications/settings/page';
import { headlineOf, hrefOf } from '@/lib/notification/content';
import type { Notification } from '@/lib/notification/types';
import { refreshUnread } from '@/lib/notification/unread';

const notification = (over: Partial<Notification> = {}): Notification => ({
  id: 1, type: 'RECRUITMENT_APPLIED', targetId: 7, subject: '첼로 구함', detail: null, read: false, createdAt: '2026-12-29T10:00:00', ...over,
});

let me = 500;
let items: Notification[];
let count: number;
beforeEach(() => {
  me += 1;
  push.mockReset(); getBff.mockReset(); postBff.mockReset(); putBff.mockReset();
  items = [notification({ id: 2, type: 'RECRUITMENT_CANCELED', detail: '다른 일정이 생겼습니다.' }), notification({ read: true })];
  count = 1;
  postBff.mockResolvedValue({ ok: true });
  getBff.mockImplementation(async (path: string) => {
    if (path.includes('identity')) return { ok: true, data: { id: me } };
    if (path.includes('unread-count')) return { ok: true, data: { count } };
    if (path.includes('email-settings')) return { ok: true, data: [{ topic: 'RECRUITMENT_RESULT', enabled: true }, { topic: 'NICKNAME', enabled: false }] };
    return { ok: true, data: { items, nextCursor: null } };
  });
});

describe('알림 화면', () => {
  it('무슨 일인지와 사유를 보여주고 읽지 않은 것을 구분한다', async () => {
    render(<NotificationsPage />);
    const canceled = await screen.findByRole('link', { name: '읽지 않음. 확정된 참여가 취소되었습니다.' });
    expect(canceled).toHaveAttribute('href', '/recruitments/7');
    expect(screen.getByText('다른 일정이 생겼습니다.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '공고에 새 지원이 왔습니다.' })).toBeInTheDocument();
  });

  it('누르면 읽음으로 바꾸고 이미 읽은 것은 다시 보내지 않는다', async () => {
    render(<NotificationsPage />);
    fireEvent.click(await screen.findByRole('link', { name: '공고에 새 지원이 왔습니다.' }));
    expect(postBff).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('link', { name: /참여가 취소/ }));
    expect(postBff).toHaveBeenCalledWith('/api/bff/notifications/2/read', undefined, me);
    expect(await screen.findByRole('link', { name: '확정된 참여가 취소되었습니다.' })).toBeInTheDocument();
  });

  it('모두 읽음은 화면에 있는 가장 새 알림까지만 보낸다', async () => {
    render(<NotificationsPage />);
    const button = await screen.findByRole('button', { name: '모두 읽음' });
    count = 0;
    fireEvent.click(button);
    expect(postBff).toHaveBeenCalledWith('/api/bff/notifications/read-all', { upToId: 2 }, me);
    await waitFor(() => expect(screen.queryByText(/읽지 않음/)).not.toBeInTheDocument());
    expect(screen.getByRole('button', { name: '모두 읽음' })).toBeDisabled();
  });

  it('모두 읽음이 실패하면 알리고 그대로 둔다', async () => {
    postBff.mockResolvedValue({ ok: false, status: 500, message: null });
    render(<NotificationsPage />);
    fireEvent.click(await screen.findByRole('button', { name: '모두 읽음' }));
    expect(await screen.findByRole('alert')).toBeInTheDocument();
    expect(screen.getByText(/읽지 않음/)).toBeInTheDocument();
  });

  it('켜 둔 사이 온 알림을 맨 위에 붙인다', async () => {
    render(<NotificationsPage />);
    await screen.findByRole('link', { name: /참여가 취소/ });
    await act(() => refreshUnread(me));
    items = [notification({ id: 3, type: 'NICKNAME_APPROVED', subject: '새이름' }), ...items];
    count = 2;
    await act(() => refreshUnread(me));
    await screen.findByText('새이름');
    expect(within(screen.getByRole('list')).getAllByRole('listitem')).toHaveLength(3);
    expect(screen.getAllByRole('link', { name: /읽지 않음|새 지원/ })[0]).toHaveAccessibleName('읽지 않음. 닉네임 변경이 승인되었습니다.');
  });

  it('다른 탭에서 하나 읽고 하나가 새로 와 수가 같아도 둘 다 반영한다', async () => {
    render(<NotificationsPage />);
    await screen.findByRole('link', { name: /읽지 않음.*참여가 취소/ });
    items = [notification({ id: 3, type: 'NICKNAME_APPROVED', subject: '새이름' }), { ...items[0], read: true }, items[1]];
    await act(() => refreshUnread(me));
    await screen.findByText('새이름');
    expect(screen.getByRole('link', { name: '확정된 참여가 취소되었습니다.' })).toBeInTheDocument();
  });

  it('첫 쪽을 한 번 못 읽어도 다음 확인에서 붙인다', async () => {
    render(<NotificationsPage />);
    await screen.findByRole('link', { name: /참여가 취소/ });
    const answer = getBff.getMockImplementation()!;
    getBff.mockImplementation((path: string) => (path === '/api/bff/notifications' ? Promise.resolve({ ok: false, status: 502 }) : answer(path)));
    items = [notification({ id: 3, type: 'NICKNAME_APPROVED', subject: '새이름' }), ...items];
    await act(() => refreshUnread(me));
    expect(screen.queryByText('새이름')).not.toBeInTheDocument();
    getBff.mockImplementation(answer);
    await act(() => refreshUnread(me));
    expect(await screen.findByText('새이름')).toBeInTheDocument();
  });

  it('모두 읽기 전에 보낸 목록 요청이 늦게 와도 읽지 않은 것으로 되돌리지 않는다', async () => {
    render(<NotificationsPage />);
    const button = await screen.findByRole('button', { name: '모두 읽음' });
    const answer = getBff.getMockImplementation()!;
    let late: (value: unknown) => void = () => {};
    getBff.mockImplementation((path: string) => (path === '/api/bff/notifications' ? new Promise((resolve) => { late = resolve; }) : answer(path)));
    await act(() => refreshUnread(me));
    const old = late;
    postBff.mockImplementation(async () => { count = 0; return { ok: true }; });
    getBff.mockImplementation((path: string) => (path.includes('unread-count') ? Promise.resolve({ ok: false, status: 502 }) : answer(path)));
    fireEvent.click(button);
    await waitFor(() => expect(screen.queryByText(/읽지 않음/)).not.toBeInTheDocument());
    await act(async () => { old({ ok: true, data: { items: [notification({ id: 0, subject: '더 오래된 공고' }), ...items], nextCursor: null } }); });
    expect(await screen.findByText('더 오래된 공고')).toBeInTheDocument();
    expect(screen.queryByText(/읽지 않음/)).not.toBeInTheDocument();
  });

  it('알림이 없을 때와 읽지 못했을 때를 구분한다', async () => {
    items = [];
    const view = render(<NotificationsPage />);
    expect(await screen.findByText('아직 받은 알림이 없습니다')).toBeInTheDocument();
    view.unmount();
    const answer = getBff.getMockImplementation()!;
    getBff.mockImplementation((path: string) => (path === '/api/bff/notifications' ? Promise.resolve({ ok: false, status: 502 }) : answer(path)));
    render(<NotificationsPage />);
    expect(await screen.findByText(/알림을 불러오지 못했습니다/)).toBeInTheDocument();
  });

  it('로그인이 끝났으면 로그인으로 보낸다', async () => {
    const answer = getBff.getMockImplementation()!;
    getBff.mockImplementation((path: string) => (path === '/api/bff/notifications' ? Promise.resolve({ ok: false, status: 401 }) : answer(path)));
    render(<NotificationsPage />);
    await waitFor(() => expect(push).toHaveBeenCalledWith(expect.stringMatching(/^\/login/)));
  });

  it('종류마다 갈 곳이 있고 모르는 종류도 깨지지 않는다', () => {
    expect(hrefOf(notification({ type: 'RECRUITMENT_ACCEPTED' }))).toBe('/recruitments/applications/me');
    expect(hrefOf(notification({ type: 'VERIFICATION_REVOKED' }))).toBe('/verified-performer');
    expect(hrefOf(notification({ type: 'NICKNAME_REJECTED' }))).toBe('/profile/account');
    expect(hrefOf(notification({ type: 'PERFORMANCE_HIDDEN', targetId: 7 }))).toBe('/performances/7');
    const unknown = notification({ type: 'LATER' as never });
    expect([headlineOf(unknown), hrefOf(unknown)]).toEqual(['새 소식이 있습니다.', '/notifications']);
  });
});

describe('메일 설정 화면', () => {
  it('지금 설정을 보여주고 누르는 대로 저장한다', async () => {
    putBff.mockResolvedValue({ ok: true });
    render(<NotificationSettingsPage />);
    const result = await screen.findByRole('switch', { name: '지원 결과 메일' });
    expect(result).toBeChecked();
    expect(screen.getByRole('switch', { name: '닉네임 변경 메일' })).not.toBeChecked();
    fireEvent.click(result);
    expect(putBff).toHaveBeenCalledWith('/api/bff/notifications/email-settings/RECRUITMENT_RESULT', { enabled: false }, me);
    expect(await screen.findByText('지원 결과 메일을 받지 않습니다.')).toBeInTheDocument();
    expect(result).not.toBeChecked();
  });

  it('저장하지 못하면 원래대로 되돌리고 알린다', async () => {
    putBff.mockResolvedValue({ ok: false, status: 500, message: null });
    render(<NotificationSettingsPage />);
    const result = await screen.findByRole('switch', { name: '지원 결과 메일' });
    fireEvent.click(result);
    expect(await screen.findByRole('alert')).toBeInTheDocument();
    expect(result).toBeChecked();
  });
});
