import { beforeEach, describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

const { replace, enter, postBff } = vi.hoisted(() => ({ replace: vi.fn(), enter: vi.fn(), postBff: vi.fn() }));
vi.mock('@/lib/navigation/loadPage', () => ({ loadPage: enter }));
vi.mock('next/navigation', () => ({ useRouter: () => ({ replace }) }));
vi.mock('@/lib/api', () => ({ postBff }));

import { NicknameForm } from '@/app/(auth)/signup/nickname/NicknameForm';

beforeEach(() => vi.clearAllMocks());

describe('닉네임 설정 페이지', () => {
  it('신규 소셜 회원은 닉네임과 필수 동의를 PATCH하고 next 경로로 이동한다', async () => {
    postBff.mockResolvedValue({ ok: true, data: null, message: null });
    const user = userEvent.setup();
    render(<NicknameForm next="/chat" />);

    await user.type(screen.getByLabelText('닉네임'), ' 새 닉네임 ');
    await user.click(screen.getByRole('checkbox', { name: /이용약관/ }));
    await user.click(screen.getByRole('checkbox', { name: /개인정보 수집/ }));
    await user.click(screen.getByRole('button', { name: '닉네임 저장' }));

    expect(postBff).toHaveBeenCalledWith('/api/bff/members/me', {
      nickname: '새 닉네임', agreedTerms: true, agreedPrivacy: true,
    });
    expect(enter).toHaveBeenCalledWith('/chat');
  });

  it('필수 동의가 없으면 저장 요청을 보내지 않는다', async () => {
    const user = userEvent.setup();
    render(<NicknameForm />);

    await user.type(screen.getByLabelText('닉네임'), '새 닉네임');
    await user.click(screen.getByRole('button', { name: '닉네임 저장' }));

    expect(postBff).not.toHaveBeenCalled();
    expect(screen.getByText('이용약관에 동의해 주세요.')).toBeInTheDocument();
    expect(screen.getByRole('checkbox', { name: /이용약관/ })).toHaveFocus();
  });

  it('가입할 수 있는 시간이 지났으면 카카오 로그인부터 다시 하게 한다', async () => {
    postBff.mockResolvedValue({ ok: false, status: 401, message: '로그인이 필요합니다.' });
    const user = userEvent.setup();
    render(<NicknameForm next="/chat" />);
    await user.type(screen.getByLabelText('닉네임'), '새 닉네임');
    for (const box of screen.getAllByRole('checkbox')) await user.click(box);
    await user.click(screen.getByRole('button', { name: '닉네임 저장' }));
    expect(screen.getByRole('link', { name: '카카오 로그인부터 다시 하기' })).toHaveAttribute('href', '/login?next=%2Fchat');
  });
});
