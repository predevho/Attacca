import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MyStatusCard } from '@/components/verification/MyStatusCard';
import type { Application } from '@/lib/verification/types';

const app: Application = {
  id: 1, memberId: 2, applicant: { id: 2, nickname: '신청자', verified: false }, statement: '5년 활동', evidenceUrls: ['http://a'],
  status: 'PENDING', decisionReason: null, decidedBy: null, decidedAt: null, createdAt: '2026-08-01T00:00', agreedPublicProfile: true,
};

describe('MyStatusCard', () => {
  it('PENDING이면 심사 중 문구', () => {
    render(<MyStatusCard application={app} />);
    expect(screen.getByRole('region', { name: '상태: 심사 중' })).toBeInTheDocument();
    expect(screen.getByText('5년 활동')).toBeInTheDocument();
  });

  it('APPROVED이면 승인 문구', () => {
    render(<MyStatusCard application={{ ...app, status: 'APPROVED' }} />);
    expect(screen.getByRole('region', { name: '상태: 승인됨' })).toBeInTheDocument();
  });

  it('REJECTED이면 사유 표시', () => {
    render(<MyStatusCard application={{ ...app, status: 'REJECTED', decisionReason: '증빙 부족' }} />);
    expect(screen.getByText('증빙 부족')).toBeInTheDocument();
  });

  it('직접 지정된 인증처럼 사유와 링크가 없으면 제목만 있는 칸을 만들지 않는다', () => {
    render(<MyStatusCard application={{ ...app, status: 'APPROVED', statement: null, evidenceUrls: [], decidedAt: '2026-08-02T00:00:00' }} />);
    expect(screen.getByRole('heading', { name: '인증 연주자입니다' })).toBeInTheDocument();
    expect(screen.getAllByRole('heading')).toHaveLength(1);
    expect(screen.getByText('2026년 8월 2일에 처리되었습니다.')).toBeInTheDocument();
  });
});
