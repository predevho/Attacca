import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { ApplyForm } from '@/components/verification/ApplyForm';

describe('ApplyForm', () => {
  it('사유 없으면 onSubmit 미호출 + 에러', () => {
    const onSubmit = vi.fn();
    render(<ApplyForm submitting={false} submitLabel="신청" onSubmit={onSubmit} />);
    fireEvent.click(screen.getByRole('button', { name: '신청' }));
    expect(onSubmit).not.toHaveBeenCalled();
    expect(screen.getByText('지원 사유를 입력해 주세요.')).toBeInTheDocument();
  });

  it('프로필 공개에 동의해야 폼 값과 함께 onSubmit', () => {
    const onSubmit = vi.fn();
    render(<ApplyForm submitting={false} submitLabel="신청" onSubmit={onSubmit} />);
    fireEvent.change(screen.getByLabelText('지원 사유'), { target: { value: '5년 활동' } });
    fireEvent.click(screen.getByRole('button', { name: '신청' }));
    const consent = screen.getByRole('checkbox', { name: '프로필 공개 동의 (필수)' });
    expect(onSubmit).not.toHaveBeenCalled();
    expect(consent).toHaveFocus();
    expect(consent).toHaveAccessibleDescription(/로그인하지 않은 사람에게도 보입니다.*동의해야 신청할 수 있습니다/);
    fireEvent.click(consent);
    fireEvent.click(screen.getByRole('button', { name: '신청' }));
    expect(onSubmit).toHaveBeenCalledWith({ statement: '5년 활동', evidenceUrls: [''], agreedPublicProfile: true });
  });

  it('잘못된 링크는 그 칸에 이유를 붙이고 초점을 옮긴다', () => {
    const onSubmit = vi.fn();
    render(<ApplyForm initial={{ statement: '5년', evidenceUrls: ['https://a.com', 'ftp://b'] }} submitting={false} submitLabel="다시 신청" onSubmit={onSubmit} />);
    fireEvent.click(screen.getByRole('button', { name: '다시 신청' }));
    const wrong = screen.getByRole('textbox', { name: '활동 링크 2' });
    expect(wrong).toHaveFocus();
    expect(wrong).toHaveAccessibleDescription(/http/);
    expect(screen.getByRole('textbox', { name: '활동 링크 1' })).not.toHaveAttribute('aria-invalid');
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('보내는 동안에는 모든 칸을 잠근다', () => {
    render(<ApplyForm submitting submitLabel="신청" onSubmit={() => {}} />);
    screen.getAllByRole('textbox').forEach((input) => expect(input).toBeDisabled());
    expect(screen.getByRole('button', { name: '+ 링크 추가' })).toBeDisabled();
  });
});
