import { beforeEach, describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

const { replace, enter, postBff } = vi.hoisted(() => ({ replace: vi.fn(), enter: vi.fn(), postBff: vi.fn() }));
// 로그인한 뒤에는 미리 받아 둔 비회원용 응답이 쓰이지 않게 문서를 새로 연다.
vi.mock('@/lib/navigation/loadPage', () => ({ loadPage: enter }));
vi.mock('next/navigation', () => ({ useRouter: () => ({ replace }) }));
vi.mock('@/lib/api', () => ({ postBff }));

import { LoginForm } from '@/app/(auth)/login/LoginForm';
import { LinkForm } from '@/app/(auth)/login/link/LinkForm';
import { WithdrawalCancelForm } from '@/app/(auth)/login/withdrawal/WithdrawalCancelForm';
import LoginPage, { ERROR_MESSAGES } from '@/app/(auth)/login/page';

const OK = { ok: true, data: null, message: null };
async function login() {
  const user = userEvent.setup();
  await user.type(screen.getByLabelText('아이디'), 'user');
  await user.type(screen.getByLabelText('비밀번호'), 'password');
  await user.click(screen.getByRole('button', { name: '로그인' }));
}

beforeEach(() => vi.clearAllMocks());

describe('로그인 화면', () => {
  it.each([[null, '/'], ['/performances/new', '/performances/new'], ['//evil.example', '/']])('next가 %s이면 로그인한 뒤 %s로 간다', async (next, target) => {
    postBff.mockResolvedValue(OK);
    render(<LoginForm initialError={null} next={next} />);
    await login();
    expect(postBff).toHaveBeenCalledWith('/api/bff/login', { loginId: 'user', password: 'password' });
    expect(enter).toHaveBeenCalledWith(target);
  });

  it('탈퇴를 신청한 회원이면 취소할지 묻는 화면으로 간다', async () => {
    postBff.mockResolvedValue({ ok: true, data: { withdrawal: true }, message: null });
    render(<LoginForm initialError={null} next="/chat" />);
    await login();
    expect(replace).toHaveBeenCalledWith('/login/withdrawal?next=%2Fchat');
  });

  it('화면이 바뀔 때까지 다시 보내지 못하게 잠가 둔다', async () => {
    postBff.mockResolvedValue(OK);
    render(<LoginForm initialError={null} />);
    await login();
    expect(screen.getByRole('button', { name: '로그인 중' })).toBeDisabled();
  });

  it('답을 기다리는 사이 다른 화면으로 갔으면 끌고 오지 않는다', async () => {
    let answer!: (value: unknown) => void;
    postBff.mockReturnValue(new Promise((resolve) => { answer = resolve; }));
    const { unmount } = render(<LoginForm initialError={null} />);
    await login();
    unmount();
    answer(OK);
    await Promise.resolve();
    expect(replace).not.toHaveBeenCalled();
  });

  it('틀리면 이유를 알리고 비밀번호 칸으로 돌아간다', async () => {
    postBff.mockResolvedValue({ ok: false, status: 401, message: '아이디 또는 비밀번호가 올바르지 않습니다.' });
    render(<LoginForm initialError={null} />);
    await login();
    expect(screen.getByRole('alert')).toHaveTextContent('아이디 또는 비밀번호가 올바르지 않습니다.');
    expect(screen.getByLabelText('비밀번호')).toHaveFocus();
    expect(screen.getByLabelText('아이디')).toHaveValue('user');
  });

  it('빈 칸이 있으면 보내지 않고 그 칸으로 간다', async () => {
    render(<LoginForm initialError={null} />);
    await userEvent.click(screen.getByRole('button', { name: '로그인' }));
    expect(screen.getByLabelText('아이디')).toHaveFocus();
    expect(screen.getByLabelText('아이디')).toHaveAccessibleDescription('아이디를 입력해 주세요.');
    expect(postBff).not.toHaveBeenCalled();
  });

  it('회원가입과 카카오 로그인에도 가려던 곳을 넘긴다', () => {
    render(<LoginForm initialError={null} next="/chat?with=2" />);
    expect(screen.getByRole('link', { name: '회원가입' })).toHaveAttribute('href', '/signup?next=%2Fchat%3Fwith%3D2');
    expect(screen.getByRole('link', { name: '카카오 로그인' })).toHaveAttribute('href', '/api/bff/oauth/kakao/start?next=%2Fchat%3Fwith%3D2');
  });

  it('next가 두 번 있거나 해석할 수 없는 주소여도 화면이 열린다', async () => {
    const twice = { next: ['/a', '/b'] } as unknown as { next?: string };
    const { unmount } = render(await LoginPage({ searchParams: Promise.resolve(twice) }));
    expect(screen.getByRole('link', { name: '회원가입' })).toHaveAttribute('href', '/signup');
    unmount();
    render(<LoginForm initialError={null} next={'/\t/['} />);
    expect(screen.getByRole('link', { name: '회원가입' })).toHaveAttribute('href', '/signup');
  });

  it('주소의 오류 코드와 가입 완료를 안내한다', async () => {
    const { unmount } = render(await LoginPage({ searchParams: Promise.resolve({ error: 'kakao_cancelled' }) }));
    expect(screen.getByRole('alert')).toHaveTextContent('카카오 로그인이 취소되었습니다.');
    unmount();
    render(await LoginPage({ searchParams: Promise.resolve({ joined: '1' }) }));
    expect(screen.getByRole('status')).toHaveTextContent('가입했습니다.');
    expect(screen.getByRole('link', { name: '아이디나 비밀번호를 잊으셨나요?' })).toHaveAttribute('href', '/password-reset');
    expect(Object.keys(ERROR_MESSAGES)).toEqual(['state', 'kakao_cancelled', 'oauth', 'oauth_link', 'oauth_link_expired', 'withdrawal_expired', 'withdrawal_closed', 'oauth_config']);
  });
});

describe('탈퇴 취소 화면', () => {
  const show = () => render(<WithdrawalCancelForm next="/chat" ticketId="T" deadline="2027.01.06 (수) 19:30" />);
  const cancel = () => userEvent.click(screen.getByRole('button', { name: '탈퇴 취소하고 로그인' }));

  it('기한을 알리고, 취소하면 가려던 곳으로 간다', async () => {
    postBff.mockResolvedValue(OK);
    show();
    expect(screen.getByText(/2027\.01\.06 \(수\) 19:30까지 취소할 수 있습니다/)).toBeInTheDocument();
    expect(postBff).not.toHaveBeenCalled();
    await cancel();
    expect(postBff).toHaveBeenCalledWith('/api/bff/withdrawal/cancel', { ticketId: 'T' });
    expect(enter).toHaveBeenCalledWith('/chat');
  });

  it('나가면 티켓을 지운 뒤 홈으로 가고, 지우지 못하면 알린다', async () => {
    postBff.mockResolvedValueOnce({ ok: false, status: 0, message: null }).mockResolvedValueOnce(OK);
    show();
    await userEvent.click(screen.getByRole('button', { name: '그대로 두고 나가기' }));
    expect(screen.getByRole('alert')).toHaveTextContent('나가지 못했습니다');
    expect(replace).not.toHaveBeenCalled();
    await userEvent.click(screen.getByRole('button', { name: '그대로 두고 나가기' }));
    expect(postBff).toHaveBeenLastCalledWith('/api/bff/withdrawal/leave', { ticketId: 'T' });
    expect(replace).toHaveBeenCalledWith('/');
  });

  it('취소하는 동안에는 나갈 수 없다', async () => {
    postBff.mockReturnValue(new Promise(() => {}));
    show();
    await cancel();
    expect(screen.getByRole('button', { name: '그대로 두고 나가기' })).toBeDisabled();
  });

  it('이어 갈 수 없으면 이유와 함께 로그인 화면으로, 서버 오류면 그대로 둔다', async () => {
    postBff.mockResolvedValueOnce({ ok: false, status: 503, message: '잠시 뒤에 다시 시도해 주세요.' })
      .mockResolvedValueOnce({ ok: true, data: { restart: 'withdrawal_closed' }, message: null });
    show();
    await cancel();
    expect(screen.getByRole('alert')).toHaveTextContent('잠시 뒤에 다시 시도해 주세요.');
    expect(replace).not.toHaveBeenCalled();
    await cancel();
    expect(replace).toHaveBeenCalledWith('/login?error=withdrawal_closed&next=%2Fchat');
  });
});

describe('카카오 계정 연결 화면', () => {
  async function submit(password = 'pw') {
    if (password) await userEvent.type(screen.getByLabelText('Attacca 비밀번호'), password);
    await userEvent.click(screen.getByRole('button', { name: '연결하고 로그인' }));
  }

  it('비밀번호가 맞으면 가려던 곳으로 간다', async () => {
    postBff.mockResolvedValue(OK);
    render(<LinkForm ticketId="T" next="/chat" />);
    await submit();
    expect(postBff).toHaveBeenCalledWith('/api/bff/oauth/link', { ticketId: 'T', password: 'pw' });
    expect(enter).toHaveBeenCalledWith('/chat');
  });

  it('틀리거나 막히면 이유를 알리고 비밀번호 칸으로 돌아간다', async () => {
    postBff.mockResolvedValue({ ok: false, status: 429, message: '15분 뒤에 다시 시도해 주세요.' });
    render(<LinkForm ticketId="T" next={null} />);
    await submit();
    expect(screen.getByLabelText('Attacca 비밀번호')).toHaveAccessibleDescription('15분 뒤에 다시 시도해 주세요.');
    expect(screen.getByLabelText('Attacca 비밀번호')).toHaveFocus();
    expect(screen.getByRole('button', { name: '연결하고 로그인' })).toBeEnabled();
  });

  it('시간이 지났으면 가려던 곳을 지키며 로그인 화면으로 보낸다', async () => {
    postBff.mockResolvedValue({ ok: true, data: { restart: 'oauth_link_expired' }, message: null });
    render(<LinkForm ticketId="T" next="/chat" />);
    await submit();
    expect(replace).toHaveBeenCalledWith('/login?error=oauth_link_expired&next=%2Fchat');
    expect(ERROR_MESSAGES.oauth_link_expired).toBeTruthy();
  });

  it('비밀번호가 비었으면 보내지 않는다', async () => {
    render(<LinkForm ticketId="T" next={null} />);
    await submit('');
    expect(postBff).not.toHaveBeenCalled();
    expect(screen.getByLabelText('Attacca 비밀번호')).toHaveFocus();
  });
});
