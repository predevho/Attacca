import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';

const router = { push: vi.fn(), back: vi.fn() };
vi.mock('next/navigation', () => ({ useRouter: () => router, useParams: () => ({ id: '1' }) }));
const getBff = vi.fn(); const deleteBff = vi.fn(); const postBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (p: string, a?: number) => getBff(p, a), deleteBff: (p: string, a: number) => deleteBff(p, a), postBff: (p: string, b: unknown, a: number) => postBff(p, b, a) }));

import PerformanceDetailPage from '@/app/performances/[id]/page';

const MEMBER = '/api/bff/performances/1';
const PUBLIC = '/api/bff/public/performances/1';
const perf = {
  id: 1, organizer: { id: 5, nickname: '주최자', verified: true }, title: '겨울 리사이틀',
  description: '소개 글', performedAt: '2027-01-04T19:30:00', venue: '예술의전당', program: '브람스\n1악장\n\n라흐마니노프',
  ticketInfo: '전석 3만원', ticketUrl: 'https://t.example/1', posterImageUrl: 'http://poster', cancellation: null, previousSchedules: [], createdAt: 'x',
};
const ok = (data: unknown) => ({ ok: true, status: 200, data });
const fail = (status: number) => ({ ok: false, status, message: 'x' });
const who = (id: number, role = 'USER') => ok({ id, nickname: 'n', role, verified: false });
let replies: Record<string, unknown>;
const at = (kst: string) => vi.setSystemTime(new Date(`${kst}:00+09:00`));

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] }); at('2026-12-29T15:00');
  [router.push, getBff, deleteBff, postBff].forEach((f) => f.mockReset());
  replies = { '/api/bff/me/identity': who(5), [MEMBER]: ok(perf), [PUBLIC]: ok({ ...perf, organizer: { nickname: '주최자', verified: true } }) };
  getBff.mockImplementation(async (p: string) => replies[p]);
});
afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); });
const title = () => screen.findByRole('heading', { level: 1, name: '겨울 리사이틀' });

describe('공연 상세', () => {
  it('날짜, 남은 날, 장소, 포스터를 보여준다', async () => {
    const { container } = render(<PerformanceDetailPage />);
    await title();
    expect(container.querySelector('time')).toHaveTextContent('2027년1월 4일월요일 19:30');
    expect(screen.getByText('6일 뒤')).toBeInTheDocument();
    expect(screen.getByText('예술의전당')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: '겨울 리사이틀 포스터' })).toBeInTheDocument();
  });

  it('프로그램은 빈 줄에서만 문단을 나누고 줄바꿈은 남긴다', async () => {
    render(<PerformanceDetailPage />);
    await title();
    const paragraphs = screen.getByRole('heading', { name: '프로그램' }).parentElement!.querySelectorAll('p');
    expect([...paragraphs].map((p) => p.textContent)).toEqual(['브람스\n1악장', '라흐마니노프']);
  });

  it('포스터를 못 불러오면 깨진 그림을 남기지 않는다', async () => {
    render(<PerformanceDetailPage />);
    fireEvent.error(await screen.findByRole('img', { name: /포스터/ }));
    expect(screen.queryByRole('img', { name: /포스터/ })).not.toBeInTheDocument();
  });
});

describe('공연 상세: 시기에 따른 예매 안내', () => {
  const link = () => screen.getByRole('link', { name: /예매·안내 보기\s*\(새 창\)/ });

  it('시작 전에는 버튼으로 크게 보여준다', async () => {
    render(<PerformanceDetailPage />);
    await title();
    expect(link()).toHaveAttribute('href', 'https://t.example/1');
    expect(link()).toHaveAttribute('target', '_blank');
    expect(link().closest('dl')).toBeNull();
  });

  it('시작한 당일에는 끝났다고 하지 않고 링크를 남긴다', async () => {
    at('2027-01-04T19:31');
    render(<PerformanceDetailPage />);
    await title();
    expect(screen.getByText('시작 시각이 지났습니다.')).toBeInTheDocument();
    expect(screen.queryByText('지난 공연입니다.')).not.toBeInTheDocument();
    expect(link().closest('dl')).not.toBeNull();
  });

  it('다음 날부터 지난 공연이라고 한다', async () => {
    at('2027-01-05T00:00');
    render(<PerformanceDetailPage />);
    await title();
    expect(screen.getByText('지난 공연입니다.')).toBeInTheDocument();
    expect(link().closest('dl')).not.toBeNull();
  });

  it('http 주소가 아니면 링크로 만들지 않고 글자로 보여준다', async () => {
    replies[MEMBER] = ok({ ...perf, ticketUrl: 'javascript:alert(1)' });
    render(<PerformanceDetailPage />);
    await title();
    expect(screen.getByText('javascript:alert(1)').closest('a')).toBeNull();
  });
});

describe('공연 상세: 보는 사람', () => {
  it('비회원은 공개 경로로 보고 관리 버튼이 없다', async () => {
    replies['/api/bff/me/identity'] = fail(401);
    render(<PerformanceDetailPage />);
    await title();
    expect(getBff).not.toHaveBeenCalledWith(MEMBER);
    expect(screen.queryByRole('group', { name: '공연 관리' })).not.toBeInTheDocument();
    expect(router.push).not.toHaveBeenCalled();
  });

  it('누구인지 확인하지 못해도, 그사이 로그인이 끝났어도 공연은 보인다', async () => {
    replies['/api/bff/me/identity'] = fail(503);
    const { unmount } = render(<PerformanceDetailPage />);
    await title();
    unmount();
    replies['/api/bff/me/identity'] = who(5);
    replies[MEMBER] = fail(401);
    replies[PUBLIC] = ok(perf); // 프로필을 공개한 주최자라 회원 번호가 있다
    render(<PerformanceDetailPage />);
    await title();
    expect(screen.queryByRole('group', { name: '공연 관리' })).not.toBeInTheDocument();
  });

  it('주최자는 수정과 삭제, 관리자는 삭제만 할 수 있다', async () => {
    const { unmount } = render(<PerformanceDetailPage />);
    expect(await screen.findByRole('link', { name: '수정' })).toHaveAttribute('href', '/performances/1/edit');
    expect(screen.getByRole('button', { name: '삭제' })).toBeInTheDocument();
    unmount();
    replies['/api/bff/me/identity'] = who(9, 'ADMIN');
    render(<PerformanceDetailPage />);
    expect(await screen.findByRole('button', { name: '삭제' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: '수정' })).not.toBeInTheDocument();
  });

  it('삭제는 확인을 받고, 진행하는 동안 다시 보내지 않는다', async () => {
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
    deleteBff.mockReturnValue(new Promise(() => {}));
    render(<PerformanceDetailPage />);
    const button = await screen.findByRole('button', { name: '삭제' });
    fireEvent.click(button);
    expect(deleteBff).not.toHaveBeenCalled();
    confirm.mockReturnValue(true);
    fireEvent.click(button); fireEvent.click(button);
    expect(deleteBff).toHaveBeenCalledTimes(1);
    expect(screen.getByRole('button', { name: '삭제 중…' })).toBeDisabled();
  });

  it('없는 공연과 서버 오류를 다르게 안내한다', async () => {
    replies[MEMBER] = fail(404);
    const { unmount } = render(<PerformanceDetailPage />);
    expect(await screen.findByText('없거나 지금은 볼 수 없는 공연입니다.')).toBeInTheDocument();
    unmount();
    replies[MEMBER] = fail(503);
    render(<PerformanceDetailPage />);
    expect(await screen.findByRole('button', { name: '다시 시도' })).toBeInTheDocument();
    expect(screen.queryByText('없거나 지금은 볼 수 없는 공연입니다.')).not.toBeInTheDocument();
  });
});

describe('공연 상세: 취소', () => {
  const canceled = { ...perf, cancellation: { reason: '연주자 부상으로\n열리지 않습니다.', canceledAt: '2026-12-29T15:00:00' } };
  const notice = () => screen.findByRole('region', { name: '취소된 공연입니다' });
  const openForm = async () => {
    fireEvent.click(await screen.findByRole('button', { name: '겨울 리사이틀 공연 취소' }));
    return screen.getByRole('textbox', { name: '취소 사유' });
  };

  it('비회원에게도 사유와 환불 문의처를 알리고, 남은 날과 큰 예매 버튼은 빼되 링크는 남긴다', async () => {
    replies['/api/bff/me/identity'] = fail(401);
    replies[PUBLIC] = ok({ ...canceled, organizer: { nickname: '주최자', verified: true } });
    render(<PerformanceDetailPage />);
    expect(await notice()).toHaveTextContent(/연주자 부상으로\s*열리지 않습니다\.2026년 12월 29일 \(화\) 15:00에 취소.*예매처에 문의/);
    expect(screen.queryByText('6일 뒤')).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: /예매·안내 보기/ }).closest('dl')).not.toBeNull();
  });

  it('취소한 공연을 지난 공연이라고 하지 않는다', async () => {
    at('2027-02-01T00:00');
    replies[MEMBER] = ok(canceled);
    render(<PerformanceDetailPage />);
    await notice();
    expect(screen.queryByText('지난 공연입니다.')).not.toBeInTheDocument();
  });

  it('주최자가 사유를 적어 취소하면 그 자리에서 바뀌고 초점이 안내로 간다', async () => {
    postBff.mockResolvedValue(ok(canceled));
    render(<PerformanceDetailPage />);
    const reason = await openForm();
    fireEvent.click(screen.getByRole('button', { name: '공연 취소하기' }));
    expect(screen.getByText('취소 사유를 입력해 주세요.')).toBeInTheDocument();
    expect(postBff).not.toHaveBeenCalled();
    fireEvent.change(reason, { target: { value: ' 연주자 부상 ' } });
    fireEvent.click(screen.getByRole('button', { name: '공연 취소하기' }));
    await waitFor(async () => expect(await notice()).toHaveFocus());
    expect(postBff).toHaveBeenCalledWith('/api/bff/performances/1/cancel', { reason: '연주자 부상' }, 5);
    const manage = within(screen.getByRole('group', { name: '공연 관리' }));
    expect(manage.queryByRole('link', { name: '수정' })).not.toBeInTheDocument();
    expect(manage.getAllByRole('button').map((b) => b.textContent)).toEqual(['삭제']);
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    deleteBff.mockResolvedValue({ ok: true });
    fireEvent.click(manage.getByRole('button', { name: '삭제' }));
    await waitFor(() => expect(deleteBff).toHaveBeenCalledWith('/api/bff/performances/1', 5));
  });

  it('취소에 실패하면 이유를 알리고 적은 사유를 남긴다', async () => {
    postBff.mockResolvedValue({ ok: false, status: 503, message: null });
    render(<PerformanceDetailPage />);
    fireEvent.change(await openForm(), { target: { value: '부상' } });
    fireEvent.click(screen.getByRole('button', { name: '공연 취소하기' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('취소하지 못했습니다. 다시 시도해 주세요.');
    expect(screen.getByRole('textbox', { name: '취소 사유' })).toHaveValue('부상');
  });

  it('관리자와 이미 열린 공연의 주최자에게는 취소가 없다', async () => {
    replies['/api/bff/me/identity'] = who(9, 'ADMIN');
    const { unmount } = render(<PerformanceDetailPage />);
    await screen.findByRole('button', { name: '삭제' });
    expect(screen.queryByRole('button', { name: /공연 취소/ })).not.toBeInTheDocument();
    unmount();
    replies['/api/bff/me/identity'] = who(5);
    at('2027-01-05T00:00');
    render(<PerformanceDetailPage />);
    await screen.findByRole('link', { name: '수정' });
    expect(screen.queryByRole('button', { name: /공연 취소/ })).not.toBeInTheDocument();
  });

  it('열릴 공연을 삭제하려 하면 취소를 권한다', async () => {
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
    render(<PerformanceDetailPage />);
    fireEvent.click(await screen.findByRole('button', { name: '삭제' }));
    expect(confirm.mock.calls[0][0]).toContain('삭제 대신 취소');
  });
});

describe('공연 상세: 일정 변경', () => {
  const moved = { ...perf, previousSchedules: [{ performedAt: '2026-12-31T19:30:00', venue: '예술의전당', changedAt: '2026-12-28T10:00:00' }] };
  const notice = () => screen.findByRole('region', { name: '일정이 바뀌었습니다' });

  it('이전 일정과 바뀐 시각, 예매처 안내를 보여준다', async () => {
    replies[MEMBER] = ok(moved);
    render(<PerformanceDetailPage />);
    expect(await notice()).toHaveTextContent(/이전: 2026년 12월 31일 \(목\) 19:302026년 12월 28일 \(월\) 10:00에 변경.*예매처에 문의/);
  });

  it('지난 공연에는 예매처 안내를 빼고, 바뀐 적이 없으면 아무것도 없다', async () => {
    at('2027-02-01T00:00');
    replies[MEMBER] = ok(moved);
    const { unmount } = render(<PerformanceDetailPage />);
    expect(await notice()).not.toHaveTextContent('예매처');
    unmount();
    replies[MEMBER] = ok(perf);
    render(<PerformanceDetailPage />);
    await title();
    expect(screen.queryByText('일정이 바뀌었습니다')).not.toBeInTheDocument();
  });
});

describe('공연 상세: 신고와 숨김', () => {
  const openForm = async () => fireEvent.click(await screen.findByRole('button', { name: '이 공연 신고하기' }));

  it('주최자와 비회원에게는 신고 버튼이 없다', async () => {
    const { unmount } = render(<PerformanceDetailPage />);
    await title();
    expect(screen.queryByRole('button', { name: '이 공연 신고하기' })).not.toBeInTheDocument();
    unmount();
    replies['/api/bff/me/identity'] = fail(401);
    render(<PerformanceDetailPage />);
    await title();
    expect(screen.queryByRole('button', { name: '이 공연 신고하기' })).not.toBeInTheDocument();
  });

  it('이유를 고르지 않거나 기타에 설명이 없으면 보내지 않는다', async () => {
    replies['/api/bff/me/identity'] = who(9);
    render(<PerformanceDetailPage />);
    await openForm();
    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));
    expect(screen.getByRole('alert')).toHaveTextContent('이유를 골라 주세요');
    fireEvent.click(screen.getByLabelText('기타'));
    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));
    expect(screen.getByLabelText(/^설명/)).toHaveFocus();
    expect(postBff).not.toHaveBeenCalled();
  });

  it('보는 계정으로 신고하고 결과로 초점을 옮긴다', async () => {
    replies['/api/bff/me/identity'] = who(9);
    postBff.mockResolvedValue({ ok: true, status: 200, data: null });
    render(<PerformanceDetailPage />);
    await openForm();
    fireEvent.click(screen.getByLabelText('실제로 열리지 않는 공연'));
    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));
    const done = await screen.findByText(/신고했습니다/);
    expect(done).toHaveFocus();
    expect(postBff).toHaveBeenCalledWith('/api/bff/reports', { targetType: 'PERFORMANCE', targetId: 1, reason: 'FAKE', description: null }, 9);
  });

  it('실패하면 적은 내용을 남기고 이유를 알린다', async () => {
    replies['/api/bff/me/identity'] = who(9);
    postBff.mockResolvedValue({ ok: false, status: 409, message: '이미 신고했습니다.' });
    render(<PerformanceDetailPage />);
    await openForm();
    fireEvent.click(screen.getByLabelText('광고나 도배'));
    fireEvent.change(screen.getByLabelText(/^설명/), { target: { value: '같은 글' } });
    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('이미 신고했습니다.');
    expect(screen.getByLabelText(/^설명/)).toHaveValue('같은 글');
  });

  it('읽는 사이 계정이 바뀌면 누구인지부터 다시 확인한다', async () => {
    getBff.mockImplementation(async (p: string, account?: number) => {
      if (p !== MEMBER || account === 5) return replies[p];
      replies['/api/bff/me/identity'] = who(5);
      return fail(409);
    });
    replies['/api/bff/me/identity'] = who(9);
    render(<PerformanceDetailPage />);
    expect(await screen.findByRole('group', { name: '공연 관리' })).toBeInTheDocument();
    expect(getBff).toHaveBeenCalledWith(MEMBER, 9);
  });

  it('숨겨진 공연은 사유를 보여주고 신고를 받지 않는다', async () => {
    replies[MEMBER] = ok({ ...perf, hiding: { reason: '확인되지 않는 공연입니다.', hiddenAt: '2026-12-29T15:00:00' } });
    replies['/api/bff/me/identity'] = who(9, 'ADMIN');
    render(<PerformanceDetailPage />);
    expect(await screen.findByRole('region', { name: '관리자가 숨긴 공연입니다' })).toHaveTextContent('확인되지 않는 공연입니다.');
    expect(screen.queryByRole('button', { name: '이 공연 신고하기' })).not.toBeInTheDocument();
  });
});
