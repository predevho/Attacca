import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { GrantForm } from '@/components/verification/GrantForm';

const submit = () => fireEvent.click(screen.getByText('인증 연주자로 지정'));
const type = (label: RegExp, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } });

describe('GrantForm', () => {
  it('회원 번호와 확인한 내용이 있어야 보내고, 빠뜨린 칸으로 초점을 옮긴다', () => {
    const onGrant = vi.fn();
    render(<GrantForm busy={false} onGrant={onGrant} />);
    submit();
    expect(screen.getByLabelText('회원 번호')).toHaveFocus();
    type(/^회원 번호/, '7');
    submit();
    expect(screen.getByLabelText('확인한 내용')).toHaveFocus();
    expect(onGrant).not.toHaveBeenCalled();
  });

  it('지정하면 양식을 비우고, 실패하면 남긴다', async () => {
    const onGrant = vi.fn().mockResolvedValueOnce(false).mockResolvedValueOnce(true);
    render(<GrantForm busy={false} onGrant={onGrant} />);
    type(/^회원 번호/, '7');
    type(/^확인한 내용/, '공식 이메일');
    submit();
    await waitFor(() => expect(onGrant).toHaveBeenCalledWith({ memberId: '7', checkedEvidence: '공식 이메일', reason: '' }));
    expect(screen.getByLabelText('회원 번호')).toHaveValue('7');
    submit();
    await waitFor(() => expect(screen.getByLabelText('회원 번호')).toHaveValue(''));
  });
});
