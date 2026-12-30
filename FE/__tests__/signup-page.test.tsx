import { beforeEach, describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

const { replace, postBff } = vi.hoisted(() => ({ replace: vi.fn(), postBff: vi.fn() }));
vi.mock('next/navigation', () => ({ useRouter: () => ({ replace }) }));
vi.mock('@/lib/api', () => ({ postBff }));

import { SignupForm } from '@/app/(auth)/signup/SignupForm';

const submit = () => userEvent.click(screen.getByRole('button', { name: '회원가입' }));
/** 이메일을 확인하고 나머지를 쓰는 화면까지 간다. */
async function verified(next?: string) {
  postBff.mockResolvedValueOnce({ ok: true, data: { resendAfter: 60 } }).mockResolvedValueOnce({ ok: true, data: { ticketId: 'T' } });
  render(<SignupForm next={next} />);
  await userEvent.type(screen.getByLabelText('이메일'), 'a@example.com');
  await userEvent.click(screen.getByRole('button', { name: '코드 받기' }));
  await userEvent.type(await screen.findByLabelText('여섯 자리 코드'), '123456');
  await userEvent.click(screen.getByRole('button', { name: '확인' }));
  await screen.findByLabelText('아이디');
  postBff.mockClear();
}
async function fill() {
  const user = userEvent.setup();
  await user.type(screen.getByLabelText('아이디'), 'cellist_01');
  await user.type(screen.getByLabelText('비밀번호'), 'validpass1');
  await user.type(screen.getByLabelText('비밀번호 확인'), 'validpass1');
  await user.type(screen.getByLabelText('닉네임'), ' 첼리스트 ');
  await user.click(screen.getByRole('checkbox', { name: /이용약관/ }));
  await user.click(screen.getByRole('checkbox', { name: /개인정보/ }));
}

beforeEach(() => vi.resetAllMocks());

describe('회원가입 화면', () => {
  it('아이디와 비밀번호 입력은 20자로 제한한다', async () => {
    await verified();
    expect(screen.getByLabelText('아이디')).toHaveAttribute('maxLength', '20');
    expect(screen.getByLabelText('비밀번호')).toHaveAttribute('maxLength', '20');
  });

  it('비밀번호 확인 칸을 벗어나면 일치하는지 안내한다', async () => {
    const user = userEvent.setup();
    await verified();
    const confirm = screen.getByLabelText('비밀번호 확인');
    await user.type(screen.getByLabelText('비밀번호'), 'validpass1');
    await user.type(confirm, 'different1');
    expect(screen.queryByText('비밀번호가 일치하지 않습니다.')).not.toBeInTheDocument();
    await user.tab();
    expect(confirm).toHaveAccessibleDescription('비밀번호가 일치하지 않습니다.');
    await user.clear(confirm);
    await user.type(confirm, 'validpass1');
    expect(screen.getByText('비밀번호가 일치합니다.')).toBeInTheDocument();
  });

  it('빈 칸을 지나가기만 했을 때는 틀렸다고 하지 않는다', async () => {
    await verified();
    await userEvent.click(screen.getByLabelText('아이디'));
    await userEvent.tab();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('제출하면 고칠 칸을 모두 알리고 첫 칸으로 간다', async () => {
    await verified();
    await submit();
    expect(screen.getAllByRole('alert')).toHaveLength(6);
    expect(screen.getByLabelText('아이디')).toHaveFocus();
    expect(postBff).not.toHaveBeenCalled();
  });

  it('가입하면 비밀번호 확인은 빼고 보내고, 가려던 곳을 들고 로그인으로 간다', async () => {
    await verified('/performances/new');
    postBff.mockResolvedValue({ ok: true, message: null });
    await fill();
    await submit();
    expect(postBff).toHaveBeenCalledWith('/api/bff/signup', {
      ticketId: 'T', loginId: 'cellist_01', password: 'validpass1', nickname: '첼리스트', agreedTerms: true, agreedPrivacy: true,
    });
    expect(replace).toHaveBeenCalledWith('/login?joined=1&next=%2Fperformances%2Fnew');
  });

  it('서버가 거절하면 이유를 알리고 쓴 내용을 남긴다', async () => {
    await verified();
    postBff.mockResolvedValue({ ok: false, status: 409, message: '이미 사용 중인 아이디입니다.' });
    await fill();
    await submit();
    expect(screen.getByRole('alert')).toHaveTextContent('이미 사용 중인 아이디입니다.');
    expect(screen.getByLabelText('아이디')).toHaveValue('cellist_01');
    expect(screen.getByRole('button', { name: '회원가입' })).toBeEnabled();
  });

  it('이메일을 확인하면 그 주소를 보여 주고 아이디 칸으로 간다', async () => {
    await verified();
    expect(screen.getByText('a@example.com')).toBeInTheDocument();
    expect(screen.getByLabelText('아이디')).toHaveFocus();
  });

  it('이메일을 다시 확인해야 하면 처음으로 돌아가되 쓴 내용은 남긴다', async () => {
    await verified();
    await fill();
    postBff.mockResolvedValueOnce({ ok: false, data: { restart: true }, message: '이메일부터 다시 확인해 주세요.' });
    await submit();
    expect(screen.getByRole('alert')).toHaveTextContent('이메일부터 다시 확인해 주세요.');
    postBff.mockResolvedValueOnce({ ok: true, data: { resendAfter: 60 } }).mockResolvedValueOnce({ ok: true, data: { ticketId: 'T2' } });
    await userEvent.type(screen.getByLabelText('이메일'), 'a@example.com');
    await userEvent.click(screen.getByRole('button', { name: '코드 받기' }));
    await userEvent.type(await screen.findByLabelText('여섯 자리 코드'), '654321');
    await userEvent.click(screen.getByRole('button', { name: '확인' }));
    expect(await screen.findByLabelText('아이디')).toHaveValue('cellist_01');
    postBff.mockResolvedValueOnce({ ok: true });
    await submit();
    expect(postBff).toHaveBeenLastCalledWith('/api/bff/signup', expect.objectContaining({ ticketId: 'T2' }));
  });
});
