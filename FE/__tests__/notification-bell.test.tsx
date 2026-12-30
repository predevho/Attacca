import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { act, render, screen } from '@testing-library/react';

const getBff = vi.fn(); const quietly = vi.fn(); const onEnded = vi.fn();
vi.mock('@/lib/api', () => ({
  getBff: (...a: unknown[]) => getBff(...a),
  peekBff: (...a: unknown[]) => { quietly(); return getBff(...a); },
}));

import { NotificationBell } from '@/components/notification/NotificationBell';

let visibility = 'visible';
const answer = (count: number) => getBff.mockResolvedValue({ ok: true, data: { count } });
const pass = (ms: number) => act(async () => { await vi.advanceTimersByTimeAsync(ms); });
let account = 100;

beforeEach(() => {
  vi.useFakeTimers();
  getBff.mockReset(); quietly.mockReset(); onEnded.mockReset();
  visibility = 'visible';
  account += 1; // 수는 모듈에 남으므로 시험마다 다른 회원으로 본다
  vi.spyOn(document, 'visibilityState', 'get').mockImplementation(() => visibility as DocumentVisibilityState);
});
afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); });

describe('NotificationBell', () => {
  it('읽지 않은 수를 숫자와 읽어 주는 이름으로 알린다', async () => {
    answer(3);
    render(<NotificationBell account={account} pathname="/" onEnded={onEnded} />);
    await pass(0);
    expect(screen.getByRole('link', { name: '알림, 읽지 않은 알림 3개' })).toHaveAttribute('href', '/notifications');
    expect(getBff).toHaveBeenCalledWith('/api/bff/notifications/unread-count', account);
  });

  it('없으면 숫자를 두지 않고, 많으면 99+로 줄인다', async () => {
    answer(0);
    render(<NotificationBell account={account} pathname="/" onEnded={onEnded} />);
    await pass(0);
    expect(screen.getByRole('link', { name: '알림' })).toHaveTextContent('');
    answer(120);
    await pass(30_000);
    expect(screen.getByRole('link')).toHaveTextContent('99+');
  });

  it('보이지 않는 탭에서는 묻지 않고 돌아오면 바로 묻는다', async () => {
    answer(0);
    render(<NotificationBell account={account} pathname="/" onEnded={onEnded} />);
    await pass(0);
    visibility = 'hidden';
    await pass(120_000);
    expect(getBff).toHaveBeenCalledTimes(1);
    visibility = 'visible';
    act(() => { document.dispatchEvent(new Event('visibilitychange')); });
    expect(getBff).toHaveBeenCalledTimes(2);
  });

  it('화면을 옮기면 다시 읽고, 떠나면 그만 묻는다', async () => {
    answer(0);
    const view = render(<NotificationBell account={account} pathname="/" onEnded={onEnded} />);
    view.rerender(<NotificationBell account={account} pathname="/feed" onEnded={onEnded} />);
    await pass(0);
    expect(getBff).toHaveBeenCalledTimes(2);
    view.unmount();
    await pass(60_000);
    expect(getBff).toHaveBeenCalledTimes(2);
  });

  it('읽지 못하면 알던 수를 그대로 둔다', async () => {
    answer(2);
    render(<NotificationBell account={account} pathname="/" onEnded={onEnded} />);
    await pass(0);
    getBff.mockResolvedValue({ ok: false, status: 502 });
    await pass(30_000);
    expect(screen.getByRole('link')).toHaveTextContent('2');
  });

  it('먼저 보낸 요청이 늦게 와도 나중 결과를 덮지 않는다', async () => {
    let late: (value: unknown) => void = () => {};
    getBff.mockReturnValueOnce(new Promise((resolve) => { late = resolve; }));
    render(<NotificationBell account={account} pathname="/" onEnded={onEnded} />);
    answer(5);
    await pass(30_000);
    await act(async () => { late({ ok: true, data: { count: 1 } }); });
    expect(screen.getByRole('link')).toHaveTextContent('5');
  });

  it('되풀이하는 확인만 조용히 하고, 탭으로 돌아온 것은 사용자가 움직인 것으로 본다', async () => {
    answer(0);
    render(<NotificationBell account={account} pathname="/" onEnded={onEnded} />);
    await pass(0);
    expect(quietly).not.toHaveBeenCalled();
    await pass(30_000);
    expect(quietly).toHaveBeenCalledTimes(1);
    act(() => { document.dispatchEvent(new Event('visibilitychange')); });
    expect(quietly).toHaveBeenCalledTimes(1);
  });

  it.each([401, 409])('확인이 %s로 끝나면 신원을 다시 보게 한다', async (status) => {
    answer(1);
    render(<NotificationBell account={account} pathname="/" onEnded={onEnded} />);
    await pass(0);
    getBff.mockResolvedValue(null); // access만 끝났다. 로그인은 살아 있다
    await pass(30_000);
    expect(onEnded).not.toHaveBeenCalled();
    getBff.mockResolvedValue({ ok: false, status });
    await pass(30_000);
    expect(onEnded).toHaveBeenCalledTimes(1);
  });

  it('계정이 바뀌면 앞 회원의 수를 보여주지 않는다', async () => {
    answer(4);
    const view = render(<NotificationBell account={account} pathname="/" onEnded={onEnded} />);
    await pass(0);
    getBff.mockReturnValue(new Promise(() => {}));
    account += 1;
    view.rerender(<NotificationBell account={account} pathname="/" onEnded={onEnded} />);
    expect(screen.getByRole('link', { name: '알림' })).toBeInTheDocument();
  });
});
