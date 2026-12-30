import { describe, it, expect, vi, beforeEach } from 'vitest';
import { act, render, screen, fireEvent, waitFor } from '@testing-library/react';

const push = vi.fn();
vi.mock('next/navigation', () => ({ useRouter: () => ({ push }) }));
const getBff = vi.fn(); const postBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (p: string) => getBff(p), postBff: (...a: unknown[]) => postBff(...a) }));

import { applicationOf } from './helpers/recruitment';
import MyApplicationsPage from '@/app/recruitments/applications/me/page';

const first = applicationOf({ applicant: { id: 2, nickname: '나', verified: false }, instrument: 'CELLO', message: '지원합니다' });
const page = { items: [first], nextCursor: null as string | null };

beforeEach(() => {
  push.mockReset(); getBff.mockReset(); postBff.mockReset();
  getBff.mockImplementation((p: string) => {
    if (p.startsWith('/api/bff/me/identity')) return Promise.resolve({ ok: true, data: { id: 2, nickname: '나', role: 'USER', verified: false } });
    if (p.startsWith('/api/bff/profile-options')) return Promise.resolve({ ok: true, data: { instruments: [{ code: 'CELLO', label: '첼로' }] } });
    if (p.startsWith('/api/bff/recruitments/applications/me')) return Promise.resolve({ ok: true, data: page });
    return Promise.resolve({ ok: false, message: 'x' });
  });
});

describe('MyApplicationsPage', () => {
  it('내 지원 목록 렌더', async () => {
    render(<MyApplicationsPage />);
    expect(await screen.findByText('지원합니다')).toBeInTheDocument();
  });

  it('철회 성공 시 상태가 철회됨으로', async () => {
    postBff.mockResolvedValue({ ok: true, data: { ...first, status: 'WITHDRAWN' } });
    render(<MyApplicationsPage />);
    fireEvent.click(await screen.findByRole('button', { name: /지원 철회$/ }));
    await waitFor(() => expect(postBff).toHaveBeenCalledWith('/api/bff/recruitments/applications/1/withdraw', undefined, 2));
    expect(await screen.findByText('철회됨')).toBeInTheDocument();
  });

  it('공고 제목이 상세로 가는 링크이고, 삭제된 공고는 링크가 아니다', async () => {
    getBff.mockImplementation(async (p: string) => (p.includes('identity') ? { ok: true, data: { id: 2 } } : p.includes('options') ? { ok: true, data: { instruments: [] } }
      : { ok: true, data: { ...page, items: [first, { ...first, id: 2, postingTitle: null, postingState: 'DELETED' }] } }));
    render(<MyApplicationsPage />);
    expect(await screen.findByRole('link', { name: '첼로 구함' })).toHaveAttribute('href', '/recruitments/7');
    expect(screen.getByText('삭제된 공고').closest('a')).toBeNull();
  });

  it('지금 볼 수 없는 공고는 링크로 만들지 않지만 지원은 거둘 수 있다', async () => {
    const answer = getBff.getMockImplementation()!;
    getBff.mockImplementation((p: string) => (p.includes('applications/me') ? Promise.resolve({ ok: true, data: { ...page, items: [{ ...first, postingState: 'HIDDEN' }] } }) : answer(p)));
    render(<MyApplicationsPage />);
    expect((await screen.findByText('첼로 구함')).closest('a')).toBeNull();
    expect(screen.getByText('지금은 공고를 볼 수 없습니다.')).toBeInTheDocument();
    expect(screen.getByText('대기 중')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '첼로 구함 지원 철회' })).toBeEnabled();
  });

  it('답을 줄 사람이 없는 지원은 기다리게 두지 않고, 이미 끝난 지원의 결과는 그대로 둔다', async () => {
    const answer = getBff.getMockImplementation()!;
    getBff.mockImplementation((p: string) => (p.includes('applications/me') ? Promise.resolve({ ok: true, data: { ...page, items: [
      { ...first, postingState: 'ABANDONED' }, { ...first, id: 2, status: 'ACCEPTED', postingState: 'ABANDONED' }, { ...first, id: 3, postingTitle: null, postingState: 'DELETED' },
    ] } }) : answer(p)));
    render(<MyApplicationsPage />);
    expect(await screen.findAllByText('처리되지 않음')).toHaveLength(2);
    expect(screen.getByText('작성자가 탈퇴해 답을 받을 수 없습니다.')).toBeInTheDocument();
    expect(screen.getByText('공고가 삭제되어 답을 받을 수 없습니다.')).toBeInTheDocument();
    expect(screen.getByText('수락됨')).toBeInTheDocument();
    expect(screen.getAllByRole('link', { name: '첼로 구함' })).toHaveLength(2);
  });

  it('철회할 수 있는 것은 대기 중인 지원뿐이다', async () => {
    getBff.mockImplementation(async (p: string) => (p.includes('identity') ? { ok: true, data: { id: 2 } } : p.includes('options') ? { ok: true, data: { instruments: [] } }
      : { ok: true, data: { ...page, items: ['ACCEPTED', 'REJECTED', 'WITHDRAWN'].map((status, i) => ({ ...first, id: i + 1, status })) } }));
    render(<MyApplicationsPage />);
    await screen.findByText('수락됨');
    expect(screen.queryByRole('button', { name: /지원 철회$/ })).not.toBeInTheDocument();
  });

  it('스무 건이 넘으면 다음 쪽도 불러온다', async () => {
    getBff.mockImplementation(async (p: string) => (p.includes('identity') ? { ok: true, data: { id: 2 } } : p.includes('options') ? { ok: true, data: { instruments: [] } }
      : { ok: true, data: !p.includes('cursor=next') ? { ...page, nextCursor: 'next' } : { ...page, items: [{ ...first, id: 21, postingTitle: '스물한 번째' }] } }));
    render(<MyApplicationsPage />);
    await screen.findByText('첼로 구함');
    await act(async () => { (globalThis as unknown as { __io: { trigger: () => void } }).__io.trigger(); });
    expect(await screen.findByText('스물한 번째')).toBeInTheDocument();
  });

  it('버튼 이름에 공고 제목이 있고, 하나를 철회하는 동안 나머지도 잠근다', async () => {
    getBff.mockImplementation(async (p: string) => (p.includes('identity') ? { ok: true, data: { id: 2 } } : p.includes('options') ? { ok: true, data: { instruments: [] } }
      : { ok: true, data: { ...page, items: [first, { ...first, id: 2, postingTitle: '비올라 구함' }] } }));
    postBff.mockReturnValue(new Promise(() => {}));
    render(<MyApplicationsPage />);
    fireEvent.click(await screen.findByRole('button', { name: '첼로 구함 지원 철회' }));
    expect(screen.getByRole('button', { name: '첼로 구함 철회 중' })).toBeDisabled();
    expect(screen.getByRole('button', { name: '비올라 구함 지원 철회' })).toBeDisabled();
  });

  it('누구인지 확인되기 전에는 지원 목록을 읽지 않는다', async () => {
    let identify!: (v: unknown) => void;
    const answer = getBff.getMockImplementation()!;
    getBff.mockImplementation((p: string) => (p.includes('identity') ? new Promise((r) => { identify = r; }) : answer(p)));
    render(<MyApplicationsPage />);
    await act(async () => {});
    expect(getBff.mock.calls.some(([p]) => p.includes('applications/me'))).toBe(false);
    await act(async () => { identify({ ok: true, data: { id: 2 } }); });
    expect(await screen.findByText('지원합니다')).toBeInTheDocument();
  });

  it('어느 파트에 지원했는지 보여준다', async () => {
    render(<MyApplicationsPage />);
    expect(await screen.findByText('첼로')).toBeInTheDocument();
  });

  describe('참여 취소', () => {
    const accepted = { ...first, status: 'ACCEPTED' as const };
    const canceled = { ...first, status: 'CANCELED' as const, cancellation: { by: 'APPLICANT', reason: '손목을 다쳤습니다', canceledAt: '2026-12-30T10:00:00' } };
    let mine: unknown;
    beforeEach(() => {
      mine = { ok: true, data: { ...page, items: [accepted] } };
      getBff.mockImplementation(async (p: string) => (p.includes('identity') ? { ok: true, data: { id: 2 } }
        : p.includes('options') ? { ok: true, data: { instruments: [] } } : mine));
    });
    const cancel = async (reason: string) => {
      fireEvent.click(await screen.findByRole('button', { name: '첼로 구함 참여 취소' }));
      fireEvent.change(screen.getByLabelText('취소 사유'), { target: { value: reason } });
      fireEvent.click(screen.getByRole('button', { name: '참여 취소하기' }));
    };

    it('수락된 지원을 사유와 함께 취소하면 취소됨으로 바뀐다', async () => {
      postBff.mockResolvedValue({ ok: true, data: canceled });
      render(<MyApplicationsPage />);
      await cancel('손목을 다쳤습니다');
      expect(await screen.findByText('취소됨')).toBeInTheDocument();
      expect(postBff).toHaveBeenCalledWith('/api/bff/recruitments/applications/1/cancel', { reason: '손목을 다쳤습니다' }, 2);
      await waitFor(() => expect(document.activeElement).toHaveTextContent('내가 참여를 취소했습니다.'));
    });

    it('실패하면 이유를 알리고 쓰던 사유를 남긴다', async () => {
      postBff.mockResolvedValue({ ok: false, status: 503, message: '잠시 후 다시 시도해 주세요.' });
      render(<MyApplicationsPage />);
      await cancel('손목을 다쳤습니다');
      expect(await screen.findByRole('alert')).toHaveTextContent('잠시 후 다시 시도해 주세요.');
      expect(screen.getByLabelText('취소 사유')).toHaveValue('손목을 다쳤습니다');
    });

    it('작성자가 먼저 취소해 409를 받으면 목록을 다시 읽어 작성자의 사유를 보여준다', async () => {
      postBff.mockImplementation(async () => {
        mine = { ok: true, data: { ...page, items: [{ ...canceled, cancellation: { ...canceled.cancellation, by: 'AUTHOR', reason: '공연이 미뤄졌습니다' } }] } };
        return { ok: false, status: 409, message: '이미 처리된 지원입니다' };
      });
      render(<MyApplicationsPage />);
      await cancel('손목을 다쳤습니다');
      expect(await screen.findByText('작성자가 참여를 취소했습니다.')).toBeInTheDocument();
      expect(screen.getByText('공연이 미뤄졌습니다')).toBeInTheDocument();
      expect(screen.getByRole('alert')).toHaveTextContent('이미 처리된 지원입니다');
      expect(screen.queryByRole('button', { name: /참여 취소/ })).not.toBeInTheDocument();
    });
  });
});
