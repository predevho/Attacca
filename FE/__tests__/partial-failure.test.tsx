import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';

const push = vi.fn();
const router = { push };
vi.mock('next/navigation', () => ({ useRouter: () => router, useParams: () => ({ id: '3' }) }));

import EditPerformancePage from '@/app/performances/[id]/edit/page';
import EditRecruitmentPage from '@/app/recruitments/[id]/edit/page';
import MyApplicationsPage from '@/app/recruitments/applications/me/page';
import VerifiedPerformerPage from '@/app/verified-performer/page';

/** 요청마다 결과가 다를 때를 확인한다. 정하지 않은 주소는 빈 성공으로 답한다. */
type Reply = { status: number; data?: unknown } | Promise<{ status: number; data?: unknown }>;
let replies: Record<string, () => Reply>;
const ME = { id: 9, nickname: '나', role: 'USER', verified: true };
const IDENTITY = 'GET /api/bff/me/identity';
const settle = () => new Promise((resolve) => setTimeout(resolve, 0));

function defer() {
  let resolve!: (v: { status: number; data?: unknown }) => void;
  const promise = new Promise<{ status: number; data?: unknown }>((r) => { resolve = r; });
  return { promise, resolve };
}

beforeEach(() => {
  push.mockReset();
  replies = { [IDENTITY]: () => ({ status: 200, data: ME }), 'GET /api/bff/profile-options': () => ({ status: 200, data: { instruments: [] } }) };
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    const { status, data = null } = await (replies[`${init?.method ?? 'GET'} ${path}`]?.() ?? { status: 200 });
    return new Response(JSON.stringify({ ok: status < 400, data, message: status < 400 ? null : '오류' }), { status });
  }));
});

describe('신원은 확인됐지만 다른 요청이 실패한 화면', () => {
  it.each([
    ['공연 수정', EditPerformancePage, 'GET /api/bff/performances/3'],
    ['공고 수정', EditRecruitmentPage, 'GET /api/bff/recruitments/3'],
    ['내 지원 현황', MyApplicationsPage, 'GET /api/bff/recruitments/applications/me'],
  ])('%s: 내용을 읽을 때 로그인이 끝났으면 로그인 화면으로 보낸다', async (_name, Page, path) => {
    replies[path] = () => ({ status: 401 });
    render(<Page />);
    await waitFor(() => expect(push).toHaveBeenCalledWith('/login'));
  });

  it.each([
    ['공연 수정', EditPerformancePage, 'GET /api/bff/performances/3'],
    ['공고 수정', EditRecruitmentPage, 'GET /api/bff/recruitments/3'],
    ['내 지원 현황', MyApplicationsPage, 'GET /api/bff/recruitments/applications/me'],
  ])('%s: 내용을 읽을 때 서버 오류면 다시 시도하게 한다', async (_name, Page, path) => {
    replies[path] = () => ({ status: 503 });
    render(<Page />);
    expect(await screen.findByRole('button', { name: '다시 시도' })).toBeInTheDocument();
    expect(screen.queryByText('아직 지원한 공고가 없습니다')).not.toBeInTheDocument();
    expect(push).not.toHaveBeenCalled();
  });
});

describe('공고 수정', () => {
  const posting = {
    id: 3, title: '비올라 구합니다', description: '설명', parts: [], full: false, region: null, payType: null, author: { id: 9, nickname: '나', verified: true },
    attachments: [], status: 'OPEN', closed: false,
  };

  it('작성자인지 확인되기 전에는 폼을 열지 않는다', async () => {
    const identity = defer();
    replies[IDENTITY] = () => identity.promise;
    replies['GET /api/bff/recruitments/3'] = () => ({ status: 200, data: posting });
    render(<EditRecruitmentPage />);
    await settle();
    expect(screen.queryByRole('button', { name: '저장' })).not.toBeInTheDocument();

    identity.resolve({ status: 200, data: ME });
    expect(await screen.findByRole('button', { name: '저장' })).toBeInTheDocument();
  });

  it('작성자가 아니면 폼을 열지 않고 상세로 보낸다', async () => {
    replies['GET /api/bff/recruitments/3'] = () => ({ status: 200, data: { ...posting, author: { ...posting.author, id: 1 } } });
    render(<EditRecruitmentPage />);
    await waitFor(() => expect(push).toHaveBeenCalledWith('/recruitments/3'));
    expect(screen.queryByRole('button', { name: '저장' })).not.toBeInTheDocument();
  });
});

describe('인증 연주자 신청', () => {
  const PATH = '/api/bff/verified-performers/applications';
  const pending = { id: 1, memberId: 9, statement: '5년', evidenceUrls: [], status: 'PENDING', decisionReason: null, decidedAt: null, createdAt: '2026-12-30T10:00:00' };

  async function apply() {
    render(<VerifiedPerformerPage />);
    fireEvent.change(await screen.findByLabelText('지원 사유'), { target: { value: '5년' } });
    fireEvent.click(screen.getByRole('checkbox', { name: /프로필 공개 동의/ }));
    fireEvent.click(screen.getByRole('button', { name: '신청' }));
  }

  it('보내는 동안 잠그고, 받은 답을 바로 보여 주며 다시 조회하지 않는다', async () => {
    const sent = defer();
    replies[`POST ${PATH}`] = () => sent.promise;
    await apply();
    expect(screen.getByRole('button', { name: '신청 중' })).toBeDisabled();
    expect(screen.getByLabelText('지원 사유')).toBeDisabled();

    const reread = vi.fn(() => ({ status: 503 }));
    replies[`GET ${PATH}/me`] = reread;
    sent.resolve({ status: 200, data: pending });
    // 초점은 제목이 나타난 다음에 옮긴다.
    await waitFor(() => expect(screen.getByRole('heading', { name: '심사 중입니다' })).toHaveFocus());
    expect(reread).not.toHaveBeenCalled();
  });

  it('답을 못 받았어도 접수됐으면 접수된 상태를 보여 준다', async () => {
    replies[`POST ${PATH}`] = () => { replies[`GET ${PATH}/me`] = () => ({ status: 200, data: pending }); return { status: 502 }; };
    await apply();
    expect(await screen.findByRole('heading', { name: '심사 중입니다' })).toBeInTheDocument();
  });

  it('접수됐는지도 확인할 수 없으면 그렇게 알리고 쓴 내용을 남긴다', async () => {
    replies[`POST ${PATH}`] = () => { replies[`GET ${PATH}/me`] = () => ({ status: 502 }); return { status: 502 }; };
    await apply();
    expect(await screen.findByText(/접수됐는지 확인하지 못했습니다/)).toBeInTheDocument();
    expect(screen.getByLabelText('지원 사유')).toHaveValue('5년');
  });

  it('보내는 사이 로그인이 끝났으면 화면을 옮기지 않고 쓴 내용을 남긴다', async () => {
    replies[`POST ${PATH}`] = () => ({ status: 401 });
    await apply();
    expect(await screen.findByText(/새 탭에서 로그인한 뒤/)).toBeInTheDocument();
    expect(screen.getByLabelText('지원 사유')).toHaveValue('5년');
    expect(push).not.toHaveBeenCalled();
  });

  it('상태를 다시 읽는 동안에는 또 누를 수 없다', async () => {
    replies[`GET ${PATH}/me`] = () => ({ status: 503 });
    render(<VerifiedPerformerPage />);
    const retry = await screen.findByRole('button', { name: '다시 시도' });
    const again = defer();
    replies[`GET ${PATH}/me`] = () => again.promise;
    fireEvent.click(retry);
    expect(screen.queryByRole('button', { name: '다시 시도' })).not.toBeInTheDocument();
    again.resolve({ status: 200, data: pending });
    expect(await screen.findByRole('heading', { name: '심사 중입니다' })).toBeInTheDocument();
  });
});
