import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';

const router = { push: vi.fn() };
vi.mock('next/navigation', () => ({ useRouter: () => router }));
const putBff = vi.fn();
const deleteBff = vi.fn();
const postBff = vi.fn();
let hasPassword = true;
const getSessions = vi.fn();
const device = (id: string, name: string, current = false) => ({ id, device: name, clientType: 'WEB', loggedInAt: '2026-12-01T10:00:00', lastUsedAt: '2026-12-02T10:00:00', current });
const TWO = [device('s1', 'Windows · Chrome', true), device('s2', 'iPhone · Safari')];
vi.mock('@/lib/api', () => ({
  getBff: (path: string) => path === '/api/bff/me/sessions' ? getSessions()
    : Promise.resolve({ ok: true, status: 200, data: { id: 1, nickname: '나', role: 'USER', verified: false, hasPassword } }),
  putBff: (...a: unknown[]) => putBff(...a),
  deleteBff: (...a: unknown[]) => deleteBff(...a),
  postBff: (...a: unknown[]) => postBff(...a),
}));

import AccountPage from '@/app/profile/account/page';

beforeEach(() => {
  vi.clearAllMocks();
  hasPassword = true;
  getSessions.mockResolvedValue({ ok: true, status: 200, data: TWO });
});
afterEach(() => vi.unstubAllGlobals());

async function show() {
  render(<AccountPage />);
  await screen.findByRole('heading', { name: '비밀번호 변경' });
}
const type = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } });

describe('비밀번호 변경', () => {
  const change = () => fireEvent.click(screen.getByRole('button', { name: '비밀번호 변경' }));
  function fill(confirm = 'newpass12') {
    type('현재 비밀번호', 'oldpass12');
    type('새 비밀번호', 'newpass12');
    type('새 비밀번호 확인', confirm);
  }

  it('잘못된 첫 칸으로 가고 보내지 않는다', async () => {
    await show();
    fill('different');
    change();
    expect(screen.getByLabelText('새 비밀번호 확인')).toHaveFocus();
    expect(screen.getByLabelText('새 비밀번호 확인')).toHaveAccessibleDescription('비밀번호가 일치하지 않습니다.');
    expect(putBff).not.toHaveBeenCalled();
  });

  it('바꾸면 칸을 비우고 알린다', async () => {
    putBff.mockResolvedValue({ ok: true });
    await show();
    fill();
    change();
    expect(await screen.findByText('비밀번호를 바꿨습니다.')).toBeInTheDocument();
    expect(putBff).toHaveBeenCalledWith('/api/bff/members/me/password', { currentPassword: 'oldpass12', newPassword: 'newpass12' });
    expect(screen.getByLabelText('현재 비밀번호')).toHaveValue('');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('실패하면 이유를 알린다', async () => {
    putBff.mockResolvedValue({ ok: false, message: '현재 비밀번호가 올바르지 않습니다.' });
    await show();
    fill();
    change();
    expect(await screen.findByRole('alert')).toHaveTextContent('현재 비밀번호가 올바르지 않습니다.');
  });
});

it('비밀번호를 바꾸는 동안에는 탈퇴를 신청할 수 없다', async () => {
  let answer!: (value: unknown) => void;
  putBff.mockReturnValue(new Promise((resolve) => { answer = resolve; }));
  await show();
  fireEvent.click(screen.getByRole('button', { name: '탈퇴하기' }));
  type('비밀번호 확인', 'oldpass12');
  type('현재 비밀번호', 'oldpass12');
  type('새 비밀번호', 'newpass12');
  type('새 비밀번호 확인', 'newpass12');
  fireEvent.click(screen.getByRole('button', { name: '비밀번호 변경' }));
  expect(screen.getByRole('button', { name: '탈퇴 신청' })).toBeDisabled();
  fireEvent.submit(screen.getByLabelText('비밀번호 확인').closest('form')!);
  expect(postBff).not.toHaveBeenCalled();
  await act(async () => answer({ ok: true }));
  expect(screen.getByRole('button', { name: '탈퇴 신청' })).toBeEnabled();
});

describe('회원 탈퇴', () => {
  const PATH = '/api/bff/members/me/withdrawal';
  const click = (name: string) => act(async () => { fireEvent.click(screen.getByRole('button', { name })); });
  async function open() {
    await show();
    await click('탈퇴하기');
  }

  it('취소하면 처음 버튼으로 초점이 돌아간다', async () => {
    await open();
    expect(screen.getByLabelText('비밀번호 확인')).toHaveFocus();
    await click('취소');
    expect(screen.getByRole('button', { name: '탈퇴하기' })).toHaveFocus();
  });

  it('비밀번호로 신청하면 전체 새로고침으로 나가고 그때까지 잠가 둔다', async () => {
    // router로 옮기면 위쪽 메뉴에 회원의 정보가 남는다.
    const replace = vi.fn();
    vi.stubGlobal('location', { replace, href: 'http://localhost/profile/account' });
    postBff.mockResolvedValue({ ok: true });
    await open();
    type('비밀번호 확인', 'oldpass12');
    await click('탈퇴 신청');
    expect(postBff).toHaveBeenCalledWith(PATH, { password: 'oldpass12' }, 1);
    expect(replace).toHaveBeenCalledWith('/login?withdrawn=1');
    expect(screen.getByRole('button', { name: '탈퇴 신청 중' })).toBeDisabled();
    expect(router.push).not.toHaveBeenCalled();
  });

  it('비었거나 틀리면 이유를 알리고 그 칸으로 돌아간다', async () => {
    postBff.mockResolvedValue({ ok: false, message: '현재 비밀번호가 일치하지 않습니다.' });
    await open();
    await click('탈퇴 신청');
    expect(postBff).not.toHaveBeenCalled();
    expect(screen.getByRole('alert')).toHaveTextContent('비밀번호를 입력해 주세요.');
    type('비밀번호 확인', 'wrong');
    await click('탈퇴 신청');
    expect(screen.getByRole('alert')).toHaveTextContent('현재 비밀번호가 일치하지 않습니다.');
    expect(screen.getByLabelText('비밀번호 확인')).toHaveFocus();
    expect(screen.getByRole('button', { name: '탈퇴 신청' })).toBeEnabled();
  });

  it('카카오로만 가입했으면 메일로 받은 코드로 신청한다', async () => {
    hasPassword = false;
    vi.stubGlobal('location', { replace: vi.fn(), href: 'http://localhost/profile/account' });
    postBff.mockResolvedValue({ ok: true });
    await open();
    expect(screen.queryByRole('button', { name: '탈퇴 신청' })).not.toBeInTheDocument();
    await click('코드 받기');
    expect(postBff).toHaveBeenCalledWith(`${PATH}/code`, undefined, 1);
    expect(screen.getByLabelText('여섯 자리 코드')).toHaveFocus();
    type('여섯 자리 코드', '12');
    await click('탈퇴 신청');
    expect(postBff).toHaveBeenCalledTimes(1);
    type('여섯 자리 코드', '123 456');
    await click('탈퇴 신청');
    expect(postBff).toHaveBeenLastCalledWith(PATH, { code: '123456' }, 1);
  });

  it('코드를 보내지 못하면 이유를 알리고 다시 해 볼 수 있다', async () => {
    hasPassword = false;
    postBff.mockResolvedValue({ ok: false, message: '메일을 너무 자주 요청했습니다.' });
    await open();
    await click('코드 받기');
    expect(screen.getByRole('alert')).toHaveTextContent('메일을 너무 자주 요청했습니다.');
    expect(screen.getByRole('button', { name: '코드 받기' })).toBeEnabled();
  });
});

describe('로그인한 기기', () => {
  const phone = () => screen.queryByRole('button', { name: 'iPhone · Safari 로그아웃' });
  const all = () => screen.queryByRole('button', { name: '이 기기를 포함해 모두 로그아웃' });
  async function open() {
    await show();
    await screen.findByText('Windows · Chrome');
  }

  it('지금 기기를 알려 주고 다른 기기에만 로그아웃을 둔다', async () => {
    await open();
    expect(screen.getByText(/지금 이 기기/)).toBeInTheDocument();
    expect(phone()).toBeEnabled();
    expect(phone()).toHaveAccessibleDescription(/12월 1일.*로그인/);
    expect(screen.queryByRole('button', { name: 'Windows · Chrome 로그아웃' })).not.toBeInTheDocument();
  });

  it('로그아웃하면 바로 빼고 알리며, 사라진 버튼 대신 제목으로 초점을 옮긴다', async () => {
    deleteBff.mockResolvedValue({ ok: true });
    await open();
    fireEvent.click(phone()!);
    expect(await screen.findByText('iPhone · Safari에서 로그아웃했습니다.')).toBeInTheDocument();
    expect(deleteBff).toHaveBeenCalledWith('/api/bff/me/sessions/s2');
    expect(phone()).not.toBeInTheDocument();
    expect(all()).not.toBeInTheDocument(); // 한 대뿐이면 필요 없다
    expect(screen.getByRole('heading', { name: '로그인한 기기' })).toHaveFocus();
  });

  it('실패하면 기기를 남기고 이유를 알린다', async () => {
    deleteBff.mockResolvedValue({ ok: false, status: 503, message: '일시적으로 인증을 처리할 수 없습니다.' });
    await open();
    fireEvent.click(phone()!);
    expect(await screen.findByRole('alert')).toHaveTextContent('일시적으로 인증을 처리할 수 없습니다.');
    expect(phone()).toBeEnabled();
  });

  it('모두 로그아웃하면 전체 새로고침으로 로그인 화면에 가고, 그동안 비밀번호 변경과 탈퇴를 막는다', async () => {
    const replace = vi.fn();
    vi.stubGlobal('location', { replace, href: 'http://localhost/profile/account' });
    deleteBff.mockResolvedValue({ ok: true });
    await open();
    await act(async () => { fireEvent.click(all()!); });
    expect(deleteBff).toHaveBeenCalledWith('/api/bff/me/sessions');
    expect(replace).toHaveBeenCalledWith('/login');
    expect(screen.getByRole('button', { name: '비밀번호 변경' })).toBeDisabled();
  });

  it('목록만 읽지 못하면 그 칸만 다시 읽는다', async () => {
    getSessions.mockResolvedValueOnce({ ok: false, status: 503, message: '안내' });
    await show();
    fireEvent.click(await screen.findByRole('button', { name: '기기 목록 다시 시도' }));
    expect(await screen.findByText('Windows · Chrome')).toBeInTheDocument();
  });

  it('비밀번호를 바꾸면 끊긴 기기가 사라지도록 다시 읽는다', async () => {
    putBff.mockResolvedValue({ ok: true });
    await open();
    getSessions.mockResolvedValue({ ok: true, status: 200, data: [device('s3', 'Windows · Chrome', true)] });
    type('현재 비밀번호', 'oldpass12');
    type('새 비밀번호', 'newpass12');
    type('새 비밀번호 확인', 'newpass12');
    fireEvent.click(screen.getByRole('button', { name: '비밀번호 변경' }));
    await waitFor(() => expect(phone()).not.toBeInTheDocument());
    expect(await screen.findByText(/지금 이 기기/)).toBeInTheDocument();
  });
});
