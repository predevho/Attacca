import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { ApplicationReviewItem } from '@/components/verification/ApplicationReviewItem';
import type { Application } from '@/lib/verification/types';

const CODE = 'ATTA-2222-3333-4444';
const pending: Application = {
  id: 1, memberId: 5, applicant: { id: 5, nickname: '신청자', verified: false }, statement: '5년 활동', evidenceUrls: ['http://a'],
  status: 'PENDING', decisionReason: null, decidedBy: null, decidedAt: null, createdAt: '2026-08-01T00:00', agreedPublicProfile: true,
  ownershipCode: { code: CODE, expiresAt: '2099-01-06T09:00:00' },
};

function show(over: Partial<Application> = {}) {
  const h = { onApprove: vi.fn(), onReject: vi.fn(), onRevoke: vi.fn() };
  render(<ApplicationReviewItem application={{ ...pending, ...over }} busy={false} {...h} />);
  return h;
}
const click = (name: string) => fireEvent.click(screen.getByRole('button', { name }));

describe('ApplicationReviewItem', () => {
  it('신청자, 사유, 링크, 찾을 코드를 보여준다', () => {
    show();
    expect(screen.getByRole('heading', { name: /신청자/ })).toHaveTextContent('#5'); // 번호는 보조로 남긴다
    expect(screen.getByText('5년 활동')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /활동 링크 1/ })).toHaveAttribute('href', 'http://a');
    expect(screen.getByText(CODE)).toBeInTheDocument();
  });

  it('무엇을 확인했는지 적어야 승인하고, 본 코드를 함께 보낸다', () => {
    const h = show();
    click('신청자 승인');
    click('승인하기');
    expect(screen.getByRole('alert')).toHaveTextContent('무엇을 확인했는지');
    expect(h.onApprove).not.toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText('확인한 내용'), { target: { value: ' 인스타그램 소개 ' } });
    click('승인하기');
    expect(h.onApprove).toHaveBeenCalledWith(CODE, '인스타그램 소개');
  });

  it('코드의 기한이 지났으면 승인할 수 없고 거절만 할 수 있다', () => {
    show({ ownershipCode: { code: CODE, expiresAt: '2020-01-01T00:00:00' } });
    expect(screen.getByText(/새 코드를 받아야 승인할 수 있습니다/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '신청자 승인' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: '신청자 거절' })).toBeInTheDocument();
  });

  it('거절 사유를 적어야 거절한다', () => {
    const h = show();
    click('신청자 거절');
    click('거절하기');
    expect(screen.getByRole('alert')).toHaveTextContent('사유');
    expect(h.onReject).not.toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText('거절 사유'), { target: { value: '증빙 부족' } });
    click('거절하기');
    expect(h.onReject).toHaveBeenCalledWith('증빙 부족');
  });

  it('관리자만 보는 내용이 신청자에게 보이는 사유로 옮겨 가지 않는다', () => {
    show();
    click('신청자 승인');
    fireEvent.change(screen.getByLabelText('확인한 내용'), { target: { value: '전화로 확인' } });
    click('닫기');
    click('신청자 거절');
    expect(screen.getByLabelText('거절 사유')).toHaveValue('');
  });

  it('승인된 신청은 확인한 내용을 보이고 철회만 할 수 있다', () => {
    const h = show({ status: 'APPROVED', ownershipCode: null, checkedEvidence: '인스타그램 소개' });
    expect(screen.getByText('확인한 내용: 인스타그램 소개')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '신청자 승인' })).not.toBeInTheDocument();
    click('신청자 철회');
    fireEvent.change(screen.getByLabelText('철회 사유'), { target: { value: '자격 상실' } });
    click('철회하기');
    expect(h.onRevoke).toHaveBeenCalledWith('자격 상실');
  });

  it('거절된 신청은 사유만 보인다', () => {
    show({ status: 'REJECTED', ownershipCode: null, decisionReason: '부족' });
    expect(screen.getByText('회원에게 남긴 말: 부족')).toBeInTheDocument();
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });

  it('표시정보가 없으면 회원 번호로 보여준다', () => {
    show({ applicant: null });
    expect(screen.getByRole('heading', { name: '회원 #5' })).toBeInTheDocument();
  });
});
