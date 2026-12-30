import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';

const push = vi.fn();
vi.mock('next/navigation', () => ({ useRouter: () => ({ push }) }));
const getBff = vi.fn(); const postBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (...a: unknown[]) => getBff(...a), postBff: (...a: unknown[]) => postBff(...a) }));

import VerifiedPerformerPage from '@/app/verified-performer/page';

function mockMe(application: unknown) {
  getBff.mockImplementation((p: string) => {
    if (p.startsWith('/api/bff/me/identity')) return Promise.resolve({ ok: true, data: { id: 2, nickname: 'A', role: 'USER', verified: false } });
    if (p.startsWith('/api/bff/verified-performers/applications/me')) return Promise.resolve({ ok: true, data: application });
    return Promise.resolve({ ok: false, message: 'x' });
  });
}
const base = { id: 1, memberId: 2, statement: '5년', evidenceUrls: [], decisionReason: null, decidedBy: null, decidedAt: null, createdAt: '2026-12-30T10:00:00' };

beforeEach(() => { push.mockReset(); getBff.mockReset(); postBff.mockReset(); });

describe('VerifiedPerformerPage', () => {
  it('이력 없으면 신청 폼', async () => {
    mockMe(null);
    render(<VerifiedPerformerPage />);
    expect(await screen.findByRole('button', { name: '신청' })).toBeInTheDocument();
  });

  it('PENDING이면 심사 중 카드(폼 없음)', async () => {
    mockMe({ ...base, status: 'PENDING' });
    render(<VerifiedPerformerPage />);
    expect(await screen.findByRole('region', { name: '상태: 심사 중' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '신청' })).not.toBeInTheDocument();
  });

  it('승인된 신청의 내용을 제목으로 나눠 보여 준다', async () => {
    mockMe({ ...base, status: 'APPROVED', evidenceUrls: ['https://example.com'] });
    render(<VerifiedPerformerPage />);
    expect(await screen.findByRole('heading', { name: '인증 연주자입니다' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: '지원 사유' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '활동 링크 1 (새 창): https://example.com' })).toBeInTheDocument();
  });

  it('REJECTED이면 사유 + 재신청 폼', async () => {
    mockMe({ ...base, status: 'REJECTED', decisionReason: '증빙 부족' });
    render(<VerifiedPerformerPage />);
    expect(await screen.findByText('증빙 부족')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '다시 신청' })).toBeInTheDocument();
    // 앞서 쓴 내용은 신청서에 채워 두고 위에 되풀이하지 않는다.
    expect(screen.getByLabelText('지원 사유')).toHaveValue('5년');
    expect(screen.queryByRole('heading', { name: '지원 사유' })).not.toBeInTheDocument();
  });

  it('신청하면 심사 중으로 바뀐다', async () => {
    let call = 0;
    getBff.mockImplementation((p: string) => {
      if (p.startsWith('/api/bff/me/identity')) return Promise.resolve({ ok: true, data: { id: 2, nickname: 'A', role: 'USER', verified: false } });
      if (p.startsWith('/api/bff/verified-performers/applications/me')) {
        call += 1;
        return Promise.resolve({ ok: true, data: call === 1 ? null : { ...base, status: 'PENDING' } });
      }
      return Promise.resolve({ ok: false, message: 'x' });
    });
    postBff.mockResolvedValue({ ok: true, data: { ...base, status: 'PENDING' } });
    render(<VerifiedPerformerPage />);
    fireEvent.change(await screen.findByLabelText('지원 사유'), { target: { value: '5년' } });
    fireEvent.click(screen.getByRole('checkbox', { name: /프로필 공개 동의/ }));
    fireEvent.click(screen.getByRole('button', { name: '신청' }));
    await waitFor(() => expect(screen.getByRole('region', { name: '상태: 심사 중' })).toBeInTheDocument());
    expect(postBff).toHaveBeenCalledWith('/api/bff/verified-performers/applications', { statement: '5년', evidenceUrls: [], agreedPublicProfile: true }, 2);
  });

  it('신청 상태는 언제나 화면의 회원 번호로 읽어 다른 계정의 신청이 섞이지 않는다', async () => {
    mockMe(null);
    postBff.mockImplementation(async () => {
      getBff.mockResolvedValue({ ok: false, status: 409, message: '다른 계정으로 로그인되어 있습니다.' });
      return { ok: false, status: 409, message: '다른 계정으로 로그인되어 있습니다.' };
    });
    render(<VerifiedPerformerPage />);
    fireEvent.change(await screen.findByLabelText('지원 사유'), { target: { value: '5년' } });
    fireEvent.click(screen.getByRole('checkbox', { name: /프로필 공개 동의/ }));
    fireEvent.click(screen.getByRole('button', { name: '신청' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('신청이 접수됐는지 확인하지 못했습니다');
    const reads = getBff.mock.calls.filter(([path]) => path.endsWith('/applications/me'));
    expect(reads).toHaveLength(2);
    expect(reads.every(([, account]) => account === 2)).toBe(true);
    expect(screen.queryByRole('region', { name: '상태: 심사 중' })).not.toBeInTheDocument();
  });

  it('신청 실패(409) 시 BE 메시지 노출', async () => {
    mockMe(null);
    postBff.mockResolvedValue({ ok: false, message: '이미 신청 중입니다.' });
    render(<VerifiedPerformerPage />);
    fireEvent.change(await screen.findByLabelText('지원 사유'), { target: { value: '5년' } });
    fireEvent.click(screen.getByRole('checkbox', { name: /프로필 공개 동의/ }));
    fireEvent.click(screen.getByRole('button', { name: '신청' }));
    expect(await screen.findByText('이미 신청 중입니다.')).toBeInTheDocument();
  });

  it('신청 내역 조회가 실패하면 새 신청 폼을 열지 않고 다시 시도하게 한다', async () => {
    getBff.mockImplementation((p: string) => {
      if (p.startsWith('/api/bff/me/identity')) return Promise.resolve({ ok: true, data: { id: 9, nickname: 'Me', role: 'USER', verified: false } });
      return Promise.resolve({ ok: false, status: 502, message: '서버 오류' });
    });
    render(<VerifiedPerformerPage />);
    expect(await screen.findByRole('button', { name: '다시 시도' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '신청' })).not.toBeInTheDocument();
  });

  it('비로그인이면 로그인으로 리다이렉트(폼 미노출)', async () => {
    getBff.mockImplementation((p: string) => {
      if (p.startsWith('/api/bff/me/identity')) return Promise.resolve({ ok: false, status: 401, message: '로그인이 필요합니다.' });
      return Promise.resolve({ ok: false, message: 'x' });
    });
    render(<VerifiedPerformerPage />);
    await waitFor(() => expect(push).toHaveBeenCalledWith('/login'));
    expect(screen.queryByRole('button', { name: '신청' })).not.toBeInTheDocument();
  });

  describe('계정 확인 코드', () => {
    const renewPath = '/api/bff/verified-performers/applications/1/ownership-code';
    const code = (value: string, expiresAt = '2099-01-06T09:00:00') => ({ code: value, expiresAt });
    const expired = { ...base, status: 'PENDING', ownershipCode: code('ATTA-2222-3333-4444', '2020-01-01T00:00:00') };

    it('심사 중이면 올릴 코드와 기한을 보여 주고 복사한다', async () => {
      const writeText = vi.fn().mockResolvedValue(undefined);
      Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
      mockMe({ ...base, status: 'PENDING', ownershipCode: code('ATTA-2222-3333-4444') });
      render(<VerifiedPerformerPage />);
      expect(await screen.findByText('ATTA-2222-3333-4444')).toBeInTheDocument();
      expect(screen.getByText('2099년 1월 6일 (화) 09:00까지')).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: '새 코드 받기' })).not.toBeInTheDocument();
      fireEvent.click(screen.getByRole('button', { name: '코드 복사' }));
      expect(await screen.findByText('코드를 복사했습니다.')).toBeInTheDocument();
      expect(writeText).toHaveBeenCalledWith('ATTA-2222-3333-4444');
    });

    it('기한이 지났으면 새로 받고, 새 코드로 초점을 옮긴다', async () => {
      mockMe(expired);
      postBff.mockResolvedValue({ ok: true, status: 200, data: { ...expired, ownershipCode: code('ATTA-5555-6666-7777') } });
      render(<VerifiedPerformerPage />);
      fireEvent.click(await screen.findByRole('button', { name: '새 코드 받기' }));
      expect(await screen.findByText('ATTA-5555-6666-7777')).toHaveFocus();
      expect(postBff).toHaveBeenCalledWith(renewPath, undefined, 2);
    });

    it('코드를 받은 적이 없는 신청에는 처음 받는다고 안내한다', async () => {
      mockMe({ ...base, status: 'PENDING', ownershipCode: null });
      render(<VerifiedPerformerPage />);
      expect(await screen.findByRole('button', { name: '코드 받기' })).toBeInTheDocument();
      expect(screen.queryByText(/기한이 지났습니다/)).not.toBeInTheDocument();
      expect(screen.getByText(/올릴 계정이 없으면/)).toBeInTheDocument();
    });

    it('그 사이 처리됐으면 결과를 다시 읽는다', async () => {
      mockMe(expired);
      postBff.mockImplementation(async () => { mockMe({ ...base, status: 'REJECTED', decisionReason: '증빙 부족' }); return { ok: false, status: 409, message: '이미 종결된 신청입니다.' }; });
      render(<VerifiedPerformerPage />);
      fireEvent.click(await screen.findByRole('button', { name: '새 코드 받기' }));
      expect(await screen.findByText('증빙 부족')).toBeInTheDocument();
    });
  });
});
