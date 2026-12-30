import { act, fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const { replace, postBff } = vi.hoisted(() => ({ replace: vi.fn(), postBff: vi.fn() }));
vi.mock('next/navigation', () => ({ useRouter: () => ({ replace }) }));
vi.mock('@/lib/api', () => ({ postBff }));

import { PasswordResetForm } from '@/app/(auth)/password-reset/PasswordResetForm';
import { EmailVerification } from '@/components/auth/EmailVerification';

const sent = { ok: true, data: { resendAfter: 60 } };
const click = (name: string) => userEvent.click(screen.getByRole('button', { name }));
async function requestCode() {
  await userEvent.type(screen.getByLabelText('이메일'), ' me@example.com ');
  await click('코드 받기');
}

beforeEach(() => vi.resetAllMocks());
afterEach(() => vi.useRealTimers());

describe('이메일 확인', () => {
  const onVerified = vi.fn();
  const show = () => render(<EmailVerification purpose="SIGNUP" onVerified={onVerified} />);

  it('틀린 주소로는 보내지 않고 그 칸으로 간다', async () => {
    show();
    await userEvent.type(screen.getByLabelText('이메일'), 'nope');
    await click('코드 받기');
    expect(postBff).not.toHaveBeenCalled();
    expect(screen.getByLabelText('이메일')).toHaveFocus();
    expect(screen.getByLabelText('이메일')).toHaveAccessibleDescription(/형식이 올바르지 않습니다/);
  });

  it('보낸 주소를 보여 주고, 코드를 바로 쓸 수 있게 한다', async () => {
    postBff.mockResolvedValue(sent);
    show();
    await requestCode();
    expect(postBff).toHaveBeenCalledWith('/api/bff/email-codes', { email: 'me@example.com', purpose: 'SIGNUP' });
    const code = screen.getByLabelText('여섯 자리 코드');
    expect(code).toHaveFocus();
    expect(code).toHaveAttribute('autocomplete', 'one-time-code');
    expect(code).toHaveAttribute('inputmode', 'numeric');
    expect(screen.getByText('me@example.com')).toBeInTheDocument();
  });

  it('공백이 섞인 코드를 붙여 넣어도 숫자만 받는다', async () => {
    postBff.mockResolvedValueOnce(sent).mockResolvedValueOnce({ ok: true, data: { ticketId: 'T' } });
    show();
    await requestCode();
    await userEvent.click(screen.getByLabelText('여섯 자리 코드'));
    await userEvent.paste('123 456');
    await click('확인');
    expect(postBff).toHaveBeenLastCalledWith('/api/bff/email-codes/verify', { email: 'me@example.com', purpose: 'SIGNUP', code: '123456' });
    expect(onVerified).toHaveBeenCalledWith({ email: 'me@example.com', ticketId: 'T' });
  });

  it('여섯 자리가 아니면 묻지 않고, 틀린 코드면 이유를 알린다', async () => {
    postBff.mockResolvedValueOnce(sent).mockResolvedValueOnce({ ok: false, message: '코드가 올바르지 않습니다.' });
    show();
    await requestCode();
    await userEvent.type(screen.getByLabelText('여섯 자리 코드'), '123');
    await click('확인');
    expect(postBff).toHaveBeenCalledTimes(1);
    await userEvent.type(screen.getByLabelText('여섯 자리 코드'), '456');
    await click('확인');
    expect(screen.getByRole('alert')).toHaveTextContent('코드가 올바르지 않습니다.');
    expect(onVerified).not.toHaveBeenCalled();
  });

  it('메일을 보내지 못하면 주소를 남기고 이유를 알린다', async () => {
    postBff.mockResolvedValue({ ok: false, message: '지금은 메일을 보낼 수 없습니다.' });
    show();
    await requestCode();
    expect(screen.getByRole('alert')).toHaveTextContent('지금은 메일을 보낼 수 없습니다.');
    expect(screen.queryByLabelText('여섯 자리 코드')).not.toBeInTheDocument();
  });

  it('기다린 뒤에 다시 보낼 수 있고, 앞의 코드는 못 쓴다고 알린다', async () => {
    vi.useFakeTimers();
    postBff.mockResolvedValue(sent);
    show();
    fireEvent.change(screen.getByLabelText('이메일'), { target: { value: 'me@example.com' } });
    await act(async () => fireEvent.click(screen.getByRole('button', { name: '코드 받기' })));
    expect(screen.getByRole('button', { name: '60초 뒤에 다시 보내기' })).toBeDisabled();
    for (let i = 0; i < 60; i++) await act(async () => vi.advanceTimersByTime(1000));
    await act(async () => fireEvent.click(screen.getByRole('button', { name: '코드 다시 보내기' })));
    expect(postBff).toHaveBeenCalledTimes(2);
    expect(screen.getByRole('status')).toHaveTextContent('앞서 받은 코드는 쓸 수 없습니다');
    expect(screen.getByRole('button', { name: '60초 뒤에 다시 보내기' })).toBeDisabled();
  });

  it('이메일을 바꾸러 돌아가면 쓴 주소가 남아 있다', async () => {
    postBff.mockResolvedValue(sent);
    show();
    await requestCode();
    await click('이메일 바꾸기');
    expect(screen.getByLabelText('이메일')).toHaveFocus();
    expect(screen.getByLabelText<HTMLInputElement>('이메일').value.trim()).toBe('me@example.com');
  });

  it('방금 보낸 주소를 다시 쓰면 또 보내지 않고 코드 칸으로 돌아간다', async () => {
    postBff.mockResolvedValue(sent);
    show();
    await requestCode();
    await click('이메일 바꾸기');
    await click('코드 받기');
    expect(screen.getByLabelText('여섯 자리 코드')).toHaveFocus();
    expect(postBff).toHaveBeenCalledTimes(1);
  });
});

describe('비밀번호 재설정 화면', () => {
  async function verified() {
    postBff.mockResolvedValueOnce(sent).mockResolvedValueOnce({ ok: true, data: { ticketId: 'T' } });
    render(<PasswordResetForm next="/chat" />);
    await requestCode();
    await userEvent.type(screen.getByLabelText('여섯 자리 코드'), '123456');
    await click('확인');
  }
  async function change(password: string, confirm = password) {
    await userEvent.type(screen.getByLabelText('새 비밀번호'), password);
    await userEvent.type(screen.getByLabelText('새 비밀번호 확인'), confirm);
    await click('비밀번호 바꾸기');
  }

  it('이메일을 확인하고 새 비밀번호를 정하면 로그인으로 간다', async () => {
    await verified();
    expect(postBff).toHaveBeenLastCalledWith('/api/bff/email-codes/verify', expect.objectContaining({ purpose: 'PASSWORD_RESET' }));
    expect(screen.getByLabelText('새 비밀번호')).toHaveFocus();
    postBff.mockResolvedValueOnce({ ok: true });
    await change('newpass123');
    expect(postBff).toHaveBeenLastCalledWith('/api/bff/password-reset', { ticketId: 'T', newPassword: 'newpass123' });
    expect(replace).toHaveBeenCalledWith('/login?reset=1&next=%2Fchat');
  });

  it('두 칸이 다르면 보내지 않는다', async () => {
    await verified();
    await change('newpass123', 'newpass124');
    expect(postBff).toHaveBeenCalledTimes(2);
    expect(screen.getByLabelText('새 비밀번호 확인')).toHaveFocus();
  });

  it('이메일 확인이 끊겼으면 이유를 알리고 처음으로 돌아간다', async () => {
    await verified();
    postBff.mockResolvedValueOnce({ ok: false, data: { restart: true }, message: '이메일부터 다시 확인해 주세요.' });
    await change('newpass123');
    expect(screen.getByLabelText('이메일')).toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent('이메일부터 다시 확인해 주세요.');
    expect(replace).not.toHaveBeenCalled();
  });
});
