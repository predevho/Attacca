import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, within } from '@testing-library/react';

const push = vi.fn();
const replace = vi.fn();
vi.mock('next/navigation', () => ({ useRouter: () => ({ push, replace }) }));
const getBff = vi.fn();
const postBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (p: string) => getBff(p), postBff: (...a: unknown[]) => postBff(...a) }));

import ChatNewPage from '@/app/chat/new/page';

const HITS = [{ id: 7, nickname: '정하윤', verified: true }, { id: 8, nickname: '김하윤', verified: false }];
let search: () => Promise<unknown>;

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
  vi.clearAllMocks();
  search = async () => ({ ok: true, status: 200, data: HITS });
  getBff.mockImplementation((p: string) => (p === '/api/bff/me/identity'
    ? Promise.resolve({ ok: true, status: 200, data: { id: 9, nickname: '나', role: 'USER', verified: false } })
    : search()));
  postBff.mockResolvedValue({ ok: true, status: 200, data: { id: 5 } });
});
afterEach(() => { vi.useRealTimers(); });

async function openAndSearch() {
  render(<ChatNewPage />);
  fireEvent.change(await screen.findByRole('searchbox', { name: '닉네임으로 회원 찾기' }), { target: { value: '하윤' } });
  await act(async () => { await vi.advanceTimersByTimeAsync(400); });
}
const result = (name: RegExp) => within(screen.getByRole('list', { name: '검색 결과' })).getByRole('button', { name });
const press = (name: string) => act(async () => { fireEvent.click(screen.getByRole('button', { name })); });

describe('새 대화', () => {
  it('사람을 고르기 전에는 시작 단추가 없다', async () => {
    await openAndSearch();
    expect(screen.getByRole('status')).toHaveTextContent('2명을 찾았습니다.');
    expect(screen.queryByRole('form', { name: '대화 시작' })).not.toBeInTheDocument();
  });

  it('한 명을 고르면 1:1로 시작하고, 뒤로 가면 목록이 나오게 자리를 바꿔 이동한다', async () => {
    await openAndSearch();
    fireEvent.click(result(/정하윤/));
    expect(result(/정하윤/)).toHaveAttribute('aria-pressed', 'true');
    await press('대화 시작');
    expect(postBff).toHaveBeenCalledWith('/api/bff/chat/rooms', { type: 'DIRECT', participantIds: [7] }, 9);
    expect(replace).toHaveBeenCalledWith('/chat/5');
  });

  it('결과를 다시 누르면 빠진다', async () => {
    await openAndSearch();
    fireEvent.click(result(/정하윤/));
    fireEvent.click(result(/정하윤/));
    expect(result(/정하윤/)).toHaveAttribute('aria-pressed', 'false');
    expect(screen.queryByRole('form', { name: '대화 시작' })).not.toBeInTheDocument();
  });

  it('두 명부터 그룹이고 이름을 붙일 수 있다', async () => {
    await openAndSearch();
    fireEvent.click(result(/정하윤/));
    fireEvent.click(result(/김하윤/));
    fireEvent.change(screen.getByRole('textbox', { name: /그룹 이름/ }), { target: { value: '하윤 모임' } });
    await press('그룹 만들기');
    expect(postBff).toHaveBeenCalledWith('/api/bff/chat/rooms', { type: 'GROUP', participantIds: [7, 8], title: '하윤 모임' }, 9);
  });

  it('한 명과도 그룹을 만들 수 있다', async () => {
    await openAndSearch();
    fireEvent.click(result(/정하윤/));
    await press('그룹으로 만들기');
    await press('그룹 만들기');
    expect(postBff).toHaveBeenCalledWith('/api/bff/chat/rooms', { type: 'GROUP', participantIds: [7] }, 9);
  });

  it('그룹에서 한 명이 되어도 적던 이름을 두고, 1:1로 바꿀 수 있다', async () => {
    await openAndSearch();
    fireEvent.click(result(/정하윤/));
    fireEvent.click(result(/김하윤/));
    fireEvent.change(screen.getByRole('textbox', { name: /그룹 이름/ }), { target: { value: '모임' } });
    await press('김하윤 빼기');
    expect(screen.getByRole('textbox', { name: /그룹 이름/ })).toHaveValue('모임');
    await press('1:1 대화로 바꾸기');
    await press('대화 시작');
    expect(postBff).toHaveBeenCalledWith('/api/bff/chat/rooms', { type: 'DIRECT', participantIds: [7] }, 9);
  });

  it('사람을 빼면 초점이 다음 사람으로, 모두 빼면 제목으로 간다', async () => {
    await openAndSearch();
    fireEvent.click(result(/정하윤/));
    fireEvent.click(result(/김하윤/));
    await press('정하윤 빼기');
    expect(screen.getByRole('button', { name: '김하윤 빼기' })).toHaveFocus();
    await press('김하윤 빼기');
    expect(screen.getByRole('heading', { name: '새 대화' })).toHaveFocus();
  });

  it('만드는 동안 잠그고 한 번만 보낸다', async () => {
    postBff.mockReturnValue(new Promise(() => {}));
    await openAndSearch();
    fireEvent.click(result(/정하윤/));
    await press('대화 시작');
    fireEvent.submit(screen.getByRole('form', { name: '대화 시작' }));
    expect(postBff).toHaveBeenCalledTimes(1);
    expect(result(/김하윤/)).toBeDisabled();
  });

  it('거절되면 고른 사람을 두고 이유를 알린다', async () => {
    postBff.mockResolvedValue({ ok: false, status: 400, message: '참여자가 올바르지 않습니다.' });
    await openAndSearch();
    fireEvent.click(result(/정하윤/));
    await press('대화 시작');
    expect(screen.getByRole('alert')).toHaveTextContent('참여자가 올바르지 않습니다.');
    expect(screen.getByRole('button', { name: '정하윤 빼기' })).toBeInTheDocument();
    expect(replace).not.toHaveBeenCalled();
  });

  it.each([[undefined], [502], [200]])('그룹의 결과를 모르면(%s) 목록부터 확인하게 한다', async (status) => {
    postBff.mockResolvedValue({ ok: false, status, message: 'x' });
    await openAndSearch();
    fireEvent.click(result(/정하윤/));
    await press('그룹으로 만들기');
    await press('그룹 만들기');
    expect(screen.getByRole('alert')).toHaveTextContent('채팅 목록을 먼저 확인해 주세요');
    expect(screen.getByRole('link', { name: '채팅 목록에서 확인하기' })).toHaveAttribute('href', '/chat');
    expect(screen.getByRole('button', { name: '그래도 다시 만들기' })).toBeInTheDocument();
  });

  it('검색이 실패한 것을 "찾지 못했다"고 하지 않고 다시 찾게 한다', async () => {
    search = async () => ({ ok: false, status: 502, message: 'x' });
    await openAndSearch();
    expect(screen.getByRole('alert')).toHaveTextContent('검색하지 못했습니다');
    expect(screen.queryByText(/찾지 못했습니다/)).not.toBeInTheDocument();
    search = async () => ({ ok: true, status: 200, data: HITS });
    await press('다시 시도');
    await act(async () => { await vi.advanceTimersByTimeAsync(400); });
    expect(result(/정하윤/)).toBeInTheDocument();
  });
});
