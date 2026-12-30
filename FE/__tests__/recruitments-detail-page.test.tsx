import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { act, render, screen, fireEvent, waitFor, within } from '@testing-library/react';
import type { Application } from '@/lib/recruitment/types';

const push = vi.fn();
const router = { push };
vi.mock('next/navigation', () => ({ useRouter: () => router, useParams: () => ({ id: '7' }) }));
const getBff = vi.fn(); const postBff = vi.fn(); const deleteBff = vi.fn(); const accounts: unknown[] = [];
vi.mock('@/lib/api', () => ({
  getBff: (p: string) => getBff(p), postBff: (p: string, b?: unknown, account?: number) => { accounts.push(account); return postBff(p, b); },
  deleteBff: (p: string, account?: number) => { accounts.push(account); return deleteBff(p); },
}));

import { applicationOf, part, SEOCHO } from './helpers/recruitment';
import RecruitmentDetailPage from '@/app/recruitments/[id]/page';

const ok = (data: unknown = null) => ({ ok: true, status: 200, data, message: null });
const fail = (status: number, message = '오류') => ({ ok: false, status, message });
const posting = { id: 7, author: { id: 9, nickname: '작성자', verified: false }, title: '피아노 반주자',
  description: '설명', parts: [part('PIANO', 2, 1, 5)], full: false, region: SEOCHO, payType: 'PAID', location: '서울', fee: '협의',
  deadline: null as string | null, status: 'OPEN', closed: false, createdAt: '', updatedAt: '' };
const application = (id: number, status = 'PENDING') => applicationOf({ id, postingTitle: '피아노 반주자',
  applicant: { id: 100 + id, nickname: `지원자${id}`, verified: false }, message: `메시지${id}`, status: status as Application['status'] });
const pageOf = (items: unknown[], nextCursor: string | null = null) => ok({ items, nextCursor });

const IDENTITY = '/api/bff/me/identity';
const POSTING = '/api/bff/recruitments/7';
const MINE = '/api/bff/recruitments/7/applications/me';
const APPLICANTS = '/api/bff/recruitments/7/applications';
let replies: Record<string, unknown>;

const ME = (id: number, role = 'USER') => ok({ id, nickname: 'X', role, verified: false });
function defer() { let resolve!: (v: unknown) => void; return { promise: new Promise((r) => { resolve = r; }), resolve }; }

beforeEach(() => {
  [push, getBff, postBff, deleteBff].forEach((f) => f.mockReset());
  accounts.length = 0;
  replies = {
    [IDENTITY]: ME(2), [POSTING]: ok(posting), [MINE]: ok(null), [APPLICANTS]: pageOf([]),
    '/api/bff/profile-options': ok({ instruments: [{ code: 'PIANO', label: '피아노' }, { code: 'VIOLIN', label: '바이올린' }] }),
  };
  getBff.mockImplementation(async (p: string) => replies[p]);
  vi.spyOn(window, 'confirm').mockReturnValue(true);
});
afterEach(() => { vi.restoreAllMocks(); });

const calls = (path: string) => getBff.mock.calls.filter(([p]) => p === path).length;
async function openForm() {
  fireEvent.click(await screen.findByRole('button', { name: '지원하기' }));
  const input = screen.getByLabelText('지원 메시지');
  return input as HTMLTextAreaElement;
}
const submit = () => fireEvent.click(screen.getByRole('button', { name: '지원 보내기' }));

describe('공고 상세: 내용', () => {
  it('조건을 한글로 보여주고, 금액이 없으면 보수 구분만 쓴다', async () => {
    replies[POSTING] = ok({ ...posting, fee: null, deadline: '2099-01-07T23:59:00' });
    render(<RecruitmentDetailPage />);
    await screen.findByRole('heading', { name: '피아노 반주자' });
    const row = (label: string) => screen.getByText(label, { selector: 'dt' }).nextElementSibling;
    await waitFor(() => expect(row('파트')).toHaveTextContent('피아노확정 1/2명 · 지원 5명'));
    expect(row('보수')).toHaveTextContent('유급');
    expect(row('지역')).toHaveTextContent('서울특별시 서초구서울');
    expect(row('마감')).toHaveTextContent('2099년 1월 7일 (수) 23:59');
  });

  it('없는 공고와 서버 오류를 다르게 안내한다', async () => {
    replies[POSTING] = fail(404);
    const { unmount } = render(<RecruitmentDetailPage />);
    expect(await screen.findByText('삭제되었거나 없는 공고입니다.')).toBeInTheDocument();
    unmount();

    replies[POSTING] = fail(503);
    render(<RecruitmentDetailPage />);
    expect(await screen.findByRole('button', { name: '다시 시도' })).toBeInTheDocument();
    expect(screen.queryByText('삭제되었거나 없는 공고입니다.')).not.toBeInTheDocument();
  });

  it('누구인지 확인되기 전에는 지원 버튼도 관리 버튼도 보이지 않는다', async () => {
    replies[IDENTITY] = new Promise(() => {});
    render(<RecruitmentDetailPage />);
    await act(async () => {});
    expect(screen.getByRole('status')).toHaveTextContent('불러오는 중');
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });
});

describe('공고 상세: 비회원', () => {
  const PUBLIC = '/api/bff/public/recruitments/7';
  beforeEach(() => {
    replies[IDENTITY] = fail(401);
    replies[PUBLIC] = ok({ ...posting, author: { nickname: '작성자', verified: true } });
  });

  it('공개 주소로 읽고, 로그인하면 이 공고로 돌아오게 한다', async () => {
    render(<RecruitmentDetailPage />);
    expect(await screen.findByRole('heading', { name: '피아노 반주자' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '로그인하고 지원하기' })).toHaveAttribute('href', '/login?next=%2Frecruitments%2F7');
    expect(screen.getByText('작성자').closest('a')).toBeNull();
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
    expect(calls(POSTING) + calls(MINE)).toBe(0);
    expect(push).not.toHaveBeenCalled();
  });

  it.each([[{ closed: true, deadline: '2020-01-01T00:00:00' }, '마감된 공고입니다.'], [{ full: true }, '모집 인원이 모두 찼습니다.']])('지원할 수 없으면 로그인하라고 하지 않는다 %#', async (over, text) => {
    replies[PUBLIC] = ok({ ...posting, author: { nickname: '작성자', verified: false }, ...over });
    render(<RecruitmentDetailPage />);
    expect(await screen.findByText(text)).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: '로그인하고 지원하기' })).not.toBeInTheDocument();
  });

  it('회원으로 읽다가 로그인이 끝났으면 비회원으로 보여준다', async () => {
    replies[IDENTITY] = ME(2);
    replies[POSTING] = fail(401);
    render(<RecruitmentDetailPage />);
    expect(await screen.findByRole('link', { name: '로그인하고 지원하기' })).toBeInTheDocument();
  });

  it('보는 사이 로그인이 끝났는데 공개 조회도 실패하면 회원으로 읽은 내용을 남기지 않는다', async () => {
    replies[IDENTITY] = ME(2);
    postBff.mockResolvedValue(ok(application(1)));
    render(<RecruitmentDetailPage />);
    fireEvent.change(await openForm(), { target: { value: '지원합니다' } });
    expect(screen.getByRole('link', { name: '작성자' })).toBeInTheDocument();
    replies[POSTING] = fail(401);
    replies[PUBLIC] = fail(503);
    submit();
    expect(await screen.findByRole('button', { name: '다시 시도' })).toBeInTheDocument();
    expect(screen.queryByText('작성자')).not.toBeInTheDocument();
  });

  it('신원을 확인하지 못했으면(5xx) 비회원으로 단정하지 않는다', async () => {
    replies[IDENTITY] = fail(503);
    render(<RecruitmentDetailPage />);
    expect(await screen.findByRole('button', { name: '다시 시도' })).toBeInTheDocument();
    expect(calls(PUBLIC)).toBe(0);
  });
});

describe('공고 상세: 지원하기', () => {
  it('버튼을 누르면 입력칸으로, 취소하면 버튼으로 초점이 가고 쓰던 글이 남는다', async () => {
    render(<RecruitmentDetailPage />);
    const input = await openForm();
    expect(input).toHaveFocus();
    fireEvent.change(input, { target: { value: '쓰던 글' } });
    fireEvent.click(screen.getByRole('button', { name: '취소' }));
    await waitFor(() => expect(screen.getByRole('button', { name: '지원하기' })).toHaveFocus());
    expect(await openForm()).toHaveValue('쓰던 글');
  });

  it('폼을 열면 보내기 버튼까지 하단 탭에 가리지 않게 스크롤한다', async () => {
    const scrolled = vi.fn();
    Element.prototype.scrollIntoView = function (this: Element, options) { scrolled(this.tagName, options); };
    try {
      render(<RecruitmentDetailPage />);
      await openForm();
      expect(scrolled).toHaveBeenCalledWith('FORM', { block: 'nearest' });
    } finally {
      Reflect.deleteProperty(Element.prototype, 'scrollIntoView');
    }
  });

  it('빈 메시지는 보내지 않는다', async () => {
    render(<RecruitmentDetailPage />);
    const input = await openForm();
    fireEvent.change(input, { target: { value: '   ' } });
    submit();
    expect(screen.getByRole('alert')).toHaveTextContent('지원 메시지를 입력해 주세요.');
    expect(input).toHaveAttribute('aria-invalid', 'true');
    expect(postBff).not.toHaveBeenCalled();
  });

  it('보내면 지원한 상태로 바뀐다', async () => {
    postBff.mockResolvedValue(ok(application(1)));
    render(<RecruitmentDetailPage />);
    fireEvent.change(await openForm(), { target: { value: '지원합니다' } });
    submit();
    expect(await screen.findByText('지원했습니다. 작성자의 답을 기다리고 있습니다.')).toBeInTheDocument();
    expect(postBff).toHaveBeenCalledWith('/api/bff/recruitments/7/applications', { instrument: 'PIANO', message: '지원합니다' });
    expect(screen.queryByRole('button', { name: /지원하기/ })).not.toBeInTheDocument();
  });

  it.each([
    ['PENDING', '지원했습니다. 작성자의 답을 기다리고 있습니다.', null],
    ['ACCEPTED', '지원이 수락되었습니다.', null],
    ['REJECTED', '지난 지원은 거절되었습니다.', '다시 지원하기'],
    ['WITHDRAWN', '지난 지원은 철회했습니다.', '다시 지원하기'],
  ])('이미 낸 지원이 %s면 상태를 보여준다', async (status, text, button) => {
    replies[MINE] = ok(application(1, status));
    render(<RecruitmentDetailPage />);
    expect(await screen.findByText(text)).toBeInTheDocument();
    if (button) expect(screen.getByRole('button', { name: button })).toBeInTheDocument();
    else expect(screen.queryByRole('button', { name: /지원하기/ })).not.toBeInTheDocument();
  });

  it('지원 상태를 확인하기 전에는 지원 버튼을 내지 않는다', async () => {
    const mine = defer();
    replies[MINE] = mine.promise;
    render(<RecruitmentDetailPage />);
    expect(await screen.findByText('지원 상태 확인 중…')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '지원하기' })).not.toBeInTheDocument();
    mine.resolve(ok(null));
    expect(await screen.findByRole('button', { name: '지원하기' })).toBeInTheDocument();
  });

  it('지원 상태 확인에 실패하면 알리고, 다시 확인하거나 그대로 지원하게 한다', async () => {
    replies[MINE] = fail(503);
    render(<RecruitmentDetailPage />);
    expect(await screen.findByText('이미 지원했는지 확인하지 못했습니다.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '지원하기' })).toBeInTheDocument();
    replies[MINE] = ok(application(1));
    fireEvent.click(screen.getByRole('button', { name: '다시 확인' }));
    expect(await screen.findByText('지원했습니다. 작성자의 답을 기다리고 있습니다.')).toBeInTheDocument();
  });

  it('보내기에 실패하면 이유를 알리고 쓰던 글을 남긴다', async () => {
    postBff.mockResolvedValue(fail(503, '잠시 후 다시 시도해 주세요.'));
    render(<RecruitmentDetailPage />);
    const input = await openForm();
    fireEvent.change(input, { target: { value: '긴 지원 글' } });
    submit();
    expect(await screen.findByText('잠시 후 다시 시도해 주세요.')).toBeInTheDocument();
    expect(input).toHaveValue('긴 지원 글');
    expect(calls(POSTING)).toBe(1);
  });

  it('그사이 마감돼 409를 받으면 공고를 다시 읽어 마감으로 바꾼다', async () => {
    postBff.mockResolvedValue(fail(409, '마감된 공고입니다'));
    render(<RecruitmentDetailPage />);
    fireEvent.change(await openForm(), { target: { value: '지원합니다' } });
    replies[POSTING] = ok({ ...posting, closed: true, status: 'CLOSED' });
    submit();
    expect(await screen.findByText('마감된 공고입니다.')).toBeInTheDocument();
    expect(screen.queryByLabelText('지원 메시지')).not.toBeInTheDocument();
  });

  it('409 뒤 상태를 다시 확인하는 동안에는 다시 보낼 수 없다', async () => {
    postBff.mockResolvedValue(fail(409, '지원할 수 없습니다.'));
    render(<RecruitmentDetailPage />);
    const input = await openForm();
    fireEvent.change(input, { target: { value: '지원합니다' } });
    const [slowPosting, slowMine] = [defer(), defer()];
    replies[POSTING] = slowPosting.promise;
    replies[MINE] = slowMine.promise;
    submit();
    await screen.findByText('지원할 수 없습니다.');
    slowMine.resolve(ok(null));
    await act(async () => {});
    expect(screen.getByRole('button', { name: '보내는 중' })).toBeDisabled();
    slowPosting.resolve(ok(posting));
    await waitFor(() => expect(screen.getByRole('button', { name: '지원 보내기' })).toBeEnabled());
    expect(input).toHaveValue('지원합니다');
    expect(postBff).toHaveBeenCalledTimes(1);
  });

  it('409 뒤 공고를 확인하지 못하면 다시 확인할 때까지 보내지 못한다', async () => {
    postBff.mockResolvedValue(fail(409, '마감된 공고입니다'));
    render(<RecruitmentDetailPage />);
    const input = await openForm();
    fireEvent.change(input, { target: { value: '지원합니다' } });
    replies[POSTING] = fail(503);
    submit();
    expect(await screen.findByText('지금 지원할 수 있는지 확인하지 못했습니다.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '지원 보내기' })).toBeDisabled();
    fireEvent.submit(input.closest('form')!);
    expect(postBff).toHaveBeenCalledTimes(1);
    expect(input).toHaveValue('지원합니다');

    replies[POSTING] = ok({ ...posting, closed: true, status: 'CLOSED' });
    fireEvent.click(screen.getByRole('button', { name: '다시 확인' }));
    const ended = await screen.findByText('마감된 공고입니다.');
    await waitFor(() => expect(ended).toHaveFocus());
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('확인하지 못한 채 폼을 닫아도 안내와 다시 확인을 남긴다', async () => {
    postBff.mockResolvedValue(fail(409, '마감된 공고입니다'));
    render(<RecruitmentDetailPage />);
    fireEvent.change(await openForm(), { target: { value: '지원합니다' } });
    replies[POSTING] = fail(503);
    submit();
    await screen.findByText('지금 지원할 수 있는지 확인하지 못했습니다.');
    fireEvent.click(screen.getByRole('button', { name: '취소' }));
    expect(screen.getByText('지금 지원할 수 있는지 확인하지 못했습니다.')).toBeInTheDocument();
    replies[POSTING] = ok(posting);
    fireEvent.click(screen.getByRole('button', { name: '다시 확인' }));
    await waitFor(() => expect(screen.queryByText('지금 지원할 수 있는지 확인하지 못했습니다.')).not.toBeInTheDocument());
    expect(screen.getByRole('button', { name: '지원하기' })).toBeInTheDocument();
  });

  it('이미 지원한 것으로 확인되면 오류를 지우고 결과로 초점을 옮긴다', async () => {
    postBff.mockResolvedValue(fail(409, '이미 지원한 공고입니다.'));
    render(<RecruitmentDetailPage />);
    fireEvent.change(await openForm(), { target: { value: '지원합니다' } });
    replies[MINE] = ok(application(1));
    submit();
    const result = await screen.findByText('지원했습니다. 작성자의 답을 기다리고 있습니다.');
    await waitFor(() => expect(result.closest('p')).toHaveFocus());
    expect(screen.queryByText('이미 지원한 공고입니다.')).not.toBeInTheDocument();
  });

  it('보내는 동안에는 메시지를 고칠 수 없다', async () => {
    postBff.mockReturnValue(new Promise(() => {}));
    render(<RecruitmentDetailPage />);
    const input = await openForm();
    fireEvent.change(input, { target: { value: '지원합니다' } });
    submit();
    expect(input).toHaveAttribute('readonly');
  });

  it('409 뒤 공고를 다시 읽다가 실패해도 보던 공고를 치우지 않는다', async () => {
    postBff.mockResolvedValue(fail(409, '이미 지원한 공고입니다.'));
    render(<RecruitmentDetailPage />);
    fireEvent.change(await openForm(), { target: { value: '지원합니다' } });
    replies[POSTING] = fail(503);
    replies[MINE] = ok(application(1));
    submit();
    expect(await screen.findByText('지원했습니다. 작성자의 답을 기다리고 있습니다.')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: '피아노 반주자' })).toBeInTheDocument();
  });

  it('지원에 성공한 뒤 늦게 온 이전 조회가 상태를 되돌리지 않는다', async () => {
    replies[MINE] = fail(503);
    postBff.mockResolvedValue(ok(application(1)));
    render(<RecruitmentDetailPage />);
    fireEvent.change(await openForm(), { target: { value: '지원합니다' } });
    const late = defer();
    replies[MINE] = late.promise;
    fireEvent.click(screen.getByRole('button', { name: '다시 확인' }));
    // 다시 확인하는 동안에는 폼이 잠시 사라지므로, 그 전에 나간 전송이 끝난 상황을 만든다.
    late.resolve(ok(null));
    await screen.findByLabelText('지원 메시지');
    const stale = defer();
    replies[MINE] = stale.promise;
    submit();
    expect(await screen.findByText('지원했습니다. 작성자의 답을 기다리고 있습니다.')).toBeInTheDocument();
    stale.resolve(ok(null));
    await act(async () => {});
    expect(screen.getByText('지원했습니다. 작성자의 답을 기다리고 있습니다.')).toBeInTheDocument();
  });

  it('마감된 공고는 지원할 수 없지만 내 지원 상태는 보인다', async () => {
    replies[POSTING] = ok({ ...posting, closed: true, status: 'CLOSED' });
    replies[MINE] = ok(application(1, 'REJECTED'));
    render(<RecruitmentDetailPage />);
    expect(await screen.findByText('마감된 공고입니다.')).toBeInTheDocument();
    expect(await screen.findByText('지난 지원은 거절되었습니다.')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /지원하기/ })).not.toBeInTheDocument();
  });
});

describe('공고 상세: 지원할 파트', () => {
  const two = { ...posting, parts: [part('PIANO', 2, 2), part('VIOLIN', 3, 1, 4)] };
  const write = (input: HTMLElement) => fireEvent.change(input, { target: { value: '지원합니다' } });

  it('파트가 여럿이면 골라야 하고, 고르지 않으면 고를 칸으로 초점을 옮긴다', async () => {
    replies[POSTING] = ok(two);
    postBff.mockResolvedValue(ok({ ...application(1), instrument: 'VIOLIN' }));
    render(<RecruitmentDetailPage />);
    write(await openForm());
    submit();
    expect(screen.getByText('지원할 파트를 골라 주세요.')).toBeInTheDocument();
    const violin = screen.getByRole('radio', { name: /바이올린/ });
    expect(violin).toHaveFocus();
    expect(postBff).not.toHaveBeenCalled();
    fireEvent.click(violin);
    submit();
    expect(await screen.findByText('지원 파트: 바이올린')).toBeInTheDocument();
    expect(postBff).toHaveBeenCalledWith('/api/bff/recruitments/7/applications', { instrument: 'VIOLIN', message: '지원합니다' });
  });

  it('인원이 찬 파트는 고를 수 없다', async () => {
    replies[POSTING] = ok(two);
    render(<RecruitmentDetailPage />);
    await openForm();
    expect(screen.getByRole('radio', { name: /피아노/ })).toBeDisabled();
    expect(screen.getByRole('radio', { name: /피아노/ })).not.toBeChecked();
  });

  it('파트가 하나면 고르는 칸이 없다', async () => {
    render(<RecruitmentDetailPage />);
    await openForm();
    expect(screen.queryByRole('radio')).not.toBeInTheDocument();
  });

  it('고른 파트가 그사이 차서 409를 받으면 다시 고르게 하고 쓰던 글은 남긴다', async () => {
    replies[POSTING] = ok({ ...two, parts: [part('PIANO', 2, 1), part('VIOLIN', 3, 1)] });
    postBff.mockResolvedValue(fail(409, '이 파트는 모집이 끝났습니다.'));
    render(<RecruitmentDetailPage />);
    write(await openForm());
    fireEvent.click(screen.getByRole('radio', { name: /피아노/ }));
    replies[POSTING] = ok(two);
    submit();
    expect(await screen.findByText('이 파트는 모집이 끝났습니다.')).toBeInTheDocument();
    await waitFor(() => expect(screen.getByRole('radio', { name: /피아노/ })).toBeDisabled());
    expect(screen.getByRole('radio', { name: /바이올린/ })).not.toBeChecked();
    expect(screen.getByLabelText('지원 메시지')).toHaveValue('지원합니다');
  });

  it('고른 파트가 없어지고 다른 파트 하나만 남아도 그 파트로 바꿔 보내지 않는다', async () => {
    replies[POSTING] = ok({ ...two, parts: [part('PIANO'), part('VIOLIN')] });
    postBff.mockResolvedValue(fail(409, '모집하지 않는 파트입니다.'));
    render(<RecruitmentDetailPage />);
    write(await openForm());
    fireEvent.click(screen.getByRole('radio', { name: /바이올린/ }));
    replies[POSTING] = ok({ ...posting, parts: [part('PIANO')] });
    submit();
    await waitFor(() => expect(screen.queryByRole('radio', { name: /바이올린/ })).not.toBeInTheDocument());
    await waitFor(() => expect(screen.getByRole('button', { name: '지원 보내기' })).toBeEnabled());
    expect(screen.getByRole('radio', { name: /피아노/ })).not.toBeChecked();
    submit();
    expect(postBff).toHaveBeenCalledTimes(1);
    const piano = screen.getByRole('radio', { name: /피아노/ });
    piano.focus();
    fireEvent.click(piano);
    expect(piano).toBeChecked();
    expect(piano).toHaveFocus();
    submit();
    expect(postBff).toHaveBeenLastCalledWith(expect.any(String), { instrument: 'PIANO', message: '지원합니다' });
  });

  it('파트가 하나뿐인 공고의 파트가 바뀌어도 다시 고르게 한다', async () => {
    postBff.mockResolvedValue(fail(409, '모집하지 않는 파트입니다.'));
    render(<RecruitmentDetailPage />);
    write(await openForm());
    replies[POSTING] = ok({ ...posting, parts: [part('VIOLIN')] });
    submit();
    expect(await screen.findByRole('radio', { name: /바이올린/ })).not.toBeChecked();
  });

  it('지원하면 지원 인원을 다시 읽는다', async () => {
    postBff.mockImplementation(async () => {
      replies[POSTING] = ok({ ...posting, parts: [part('PIANO', 2, 1, 6)] });
      return ok(application(1));
    });
    render(<RecruitmentDetailPage />);
    write(await openForm());
    submit();
    expect(await screen.findByText('확정 1/2명 · 지원 6명')).toBeInTheDocument();
    expect(accounts).toEqual([2]);
  });

  it('지원은 됐는데 지원 인원을 읽지 못하면 지원 상태는 그대로 두고 다시 불러오게 한다', async () => {
    postBff.mockResolvedValue(ok(application(1)));
    render(<RecruitmentDetailPage />);
    write(await openForm());
    replies[POSTING] = fail(503);
    submit();
    const retry = await screen.findByRole('button', { name: '다시 불러오기' });
    expect(screen.getByText('지원했습니다. 작성자의 답을 기다리고 있습니다.')).toBeInTheDocument();
    replies[POSTING] = ok({ ...posting, parts: [part('PIANO', 2, 1, 6)] });
    fireEvent.click(retry);
    expect(await screen.findByText('확정 1/2명 · 지원 6명')).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByRole('button', { name: '다시 불러오기' })).not.toBeInTheDocument());
  });

  it('모든 파트가 차면 지원 버튼 대신 모집이 찼다고 알린다', async () => {
    replies[POSTING] = ok({ ...posting, parts: [part('PIANO', 2, 2)], full: true });
    render(<RecruitmentDetailPage />);
    expect(await screen.findByText('모집 인원이 모두 찼습니다.')).toBeInTheDocument();
    expect(screen.getByText('모집 완료')).toBeInTheDocument();
    await act(async () => {});
    expect(screen.queryByRole('button', { name: '지원하기' })).not.toBeInTheDocument();
  });

  it('작성자가 참여를 취소했으면 사유를 보여주고 다시 지원할 수 있다', async () => {
    replies[MINE] = ok({ ...application(1, 'CANCELED'), cancellation: { by: 'AUTHOR', reason: '공연이 미뤄졌습니다', canceledAt: '2026-12-30T10:00:00' } });
    render(<RecruitmentDetailPage />);
    expect(await screen.findByText('작성자가 참여를 취소했습니다.')).toBeInTheDocument();
    expect(screen.getByText('공연이 미뤄졌습니다')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '다시 지원하기' })).toBeInTheDocument();
  });
});

describe('공고 상세: 작성자', () => {
  beforeEach(() => { replies[IDENTITY] = ME(9); });

  it('관리 버튼과 지원자를 보여주고, 자기 공고에는 지원 버튼이 없다', async () => {
    replies[APPLICANTS] = pageOf([application(1)]);
    render(<RecruitmentDetailPage />);
    expect(await screen.findByText('지원자1')).toBeInTheDocument();
    const manage = within(screen.getByRole('group', { name: '공고 관리' }));
    expect(manage.getByRole('link', { name: '수정' })).toHaveAttribute('href', '/recruitments/7/edit');
    expect(manage.getByRole('button', { name: '모집 마감' })).toBeInTheDocument();
    expect(manage.getByRole('button', { name: '삭제' })).toBeInTheDocument();
    expect(calls(MINE)).toBe(0);
  });

  it('관리자는 남의 공고를 지울 수만 있다', async () => {
    replies[IDENTITY] = ME(1, 'ADMIN');
    render(<RecruitmentDetailPage />);
    const manage = within(await screen.findByRole('group', { name: '공고 관리' }));
    expect(manage.getByRole('button', { name: '삭제' })).toBeInTheDocument();
    expect(manage.queryByRole('link', { name: '수정' })).not.toBeInTheDocument();
    expect(manage.queryByRole('button', { name: '모집 마감' })).not.toBeInTheDocument();
  });

  it('지원자 조회 실패를 지원자 없음으로 보여주지 않는다', async () => {
    replies[APPLICANTS] = fail(503);
    render(<RecruitmentDetailPage />);
    expect(await screen.findByText('지원자 목록을 불러오지 못했습니다.')).toBeInTheDocument();
    expect(screen.queryByText('아직 지원자가 없습니다.')).not.toBeInTheDocument();
    replies[APPLICANTS] = pageOf([]);
    fireEvent.click(screen.getByRole('button', { name: '다시 시도' }));
    expect(await screen.findByText('아직 지원자가 없습니다.')).toBeInTheDocument();
  });

  it('스물한 번째 지원자도 불러와 수락할 수 있고, 그 지원만 바뀐다', async () => {
    replies[APPLICANTS] = pageOf([application(1)], 'next');
    replies['/api/bff/recruitments/7/applications?cursor=next'] = pageOf([application(21)]);
    postBff.mockResolvedValue(ok(application(21, 'ACCEPTED')));
    render(<RecruitmentDetailPage />);
    await screen.findByText('지원자1');
    await act(async () => { (globalThis as unknown as { __io: { trigger: () => void } }).__io.trigger(); });
    fireEvent.click(await screen.findByRole('button', { name: '지원자21 수락' }));
    expect(await screen.findByText('수락됨')).toBeInTheDocument();
    expect(postBff).toHaveBeenCalledWith('/api/bff/recruitments/applications/21/accept', undefined);
    expect(screen.getByRole('button', { name: '지원자1 수락' })).toBeEnabled();
  });

  it('수락을 연타해도 요청은 한 번만 나간다', async () => {
    replies[APPLICANTS] = pageOf([application(1)]);
    postBff.mockReturnValue(new Promise(() => {}));
    render(<RecruitmentDetailPage />);
    const accept = await screen.findByRole('button', { name: '지원자1 수락' });
    fireEvent.click(accept); fireEvent.click(accept);
    expect(postBff).toHaveBeenCalledTimes(1);
  });

  it('마감과 삭제는 되돌리기 어려우므로 확인을 받고, 취소하면 요청하지 않는다', async () => {
    vi.mocked(window.confirm).mockReturnValue(false);
    render(<RecruitmentDetailPage />);
    fireEvent.click(await screen.findByRole('button', { name: '모집 마감' }));
    fireEvent.click(screen.getByRole('button', { name: '삭제' }));
    expect(window.confirm).toHaveBeenCalledTimes(2);
    expect(postBff).not.toHaveBeenCalled();
    expect(deleteBff).not.toHaveBeenCalled();
  });

  it('마감하는 동안 다시 눌러도 요청은 한 번이고, 끝나면 마감으로 바뀐다', async () => {
    const closing = defer();
    postBff.mockReturnValue(closing.promise);
    render(<RecruitmentDetailPage />);
    fireEvent.click(await screen.findByRole('button', { name: '모집 마감' }));
    fireEvent.click(screen.getByRole('button', { name: '마감 중…' }));
    expect(postBff).toHaveBeenCalledTimes(1);
    replies[POSTING] = ok({ ...posting, closed: true, status: 'CLOSED' });
    closing.resolve(ok());
    expect(await screen.findByText('마감됨')).toBeInTheDocument();
  });

  it('409를 받아도 뒤쪽 지원의 취소 사유를 쓰던 칸은 그대로 남는다', async () => {
    replies[APPLICANTS] = pageOf([application(1)], 'next');
    replies['/api/bff/recruitments/7/applications?cursor=next'] = pageOf([application(21, 'ACCEPTED')]);
    postBff.mockResolvedValue(fail(409, '이미 처리된 지원입니다'));
    render(<RecruitmentDetailPage />);
    await screen.findByText('지원자1');
    await act(async () => { (globalThis as unknown as { __io: { trigger: () => void } }).__io.trigger(); });
    fireEvent.click(await screen.findByRole('button', { name: '지원자21 수락 취소' }));
    fireEvent.change(screen.getByLabelText('취소 사유'), { target: { value: '쓰던 사유' } });
    fireEvent.click(screen.getByRole('button', { name: '지원자1 수락' }));
    await screen.findByText('이미 처리된 지원입니다');
    await waitFor(() => expect(screen.getByRole('button', { name: '지원자1 수락' })).toBeEnabled());
    expect(screen.getByLabelText('취소 사유')).toHaveValue('쓰던 사유');
  });

  it('마감한 뒤 늦게 온 이전 조회가 모집 중으로 되돌리지 않는다', async () => {
    replies[APPLICANTS] = pageOf([application(1)]);
    postBff.mockImplementation(async (p: string) => (p.endsWith('/close') ? ok() : ok(application(1, 'ACCEPTED'))));
    render(<RecruitmentDetailPage />);
    const stale = defer();
    fireEvent.click(await screen.findByRole('button', { name: '지원자1 수락' }).then((b) => { replies[POSTING] = stale.promise; return b; }));
    await screen.findByText('수락됨');
    replies[POSTING] = ok({ ...posting, closed: true, status: 'CLOSED' });
    fireEvent.click(screen.getByRole('button', { name: '모집 마감' }));
    await screen.findByText('마감됨');
    stale.resolve(ok(posting));
    await act(async () => {});
    expect(screen.getByText('마감됨')).toBeInTheDocument();
    expect(accounts).toEqual([9, 9]);
  });

  it('수락한 뒤 모집 현황을 읽지 못하면 알리고 다시 불러오게 한다', async () => {
    replies[APPLICANTS] = pageOf([application(1)]);
    postBff.mockResolvedValue(ok(application(1, 'ACCEPTED')));
    render(<RecruitmentDetailPage />);
    const accept = await screen.findByRole('button', { name: '지원자1 수락' });
    replies[POSTING] = fail(503);
    fireEvent.click(accept);
    const retry = await screen.findByRole('button', { name: '다시 불러오기' });
    replies[POSTING] = ok({ ...posting, parts: [part('PIANO', 2, 2, 5)], full: true });
    fireEvent.click(retry);
    expect(await screen.findByText('모집 완료 · 2명 확정')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '다시 불러오기' })).not.toBeInTheDocument();
  });

  it('삭제 요청에 이 화면을 보는 회원을 함께 보낸다', async () => {
    deleteBff.mockResolvedValue(ok());
    render(<RecruitmentDetailPage />);
    fireEvent.click(await screen.findByRole('button', { name: '삭제' }));
    await waitFor(() => expect(push).toHaveBeenCalledWith('/recruitments'));
    expect(accounts).toEqual([9]);
  });

  it('수락하면 확정 인원을 다시 읽어, 자리가 다 찬 파트는 더 수락하지 못하게 한다', async () => {
    replies[APPLICANTS] = pageOf([application(1), application(2)]);
    postBff.mockImplementation(async () => {
      replies[POSTING] = ok({ ...posting, parts: [part('PIANO', 2, 2, 5)], full: true });
      return ok(application(1, 'ACCEPTED'));
    });
    render(<RecruitmentDetailPage />);
    fireEvent.click(await screen.findByRole('button', { name: '지원자1 수락' }));
    expect(await screen.findByText('모집 완료 · 2명 확정')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '지원자2 수락' })).toBeDisabled();
    expect(calls(APPLICANTS)).toBe(1);
  });

  it('지원자가 먼저 철회해 409를 받으면 그 지원이 나올 때까지 목록을 다시 읽는다', async () => {
    const second = '/api/bff/recruitments/7/applications?cursor=next';
    replies[APPLICANTS] = pageOf([application(1)], 'next');
    replies[second] = pageOf([application(21)]);
    postBff.mockImplementation(async () => {
      replies[second] = pageOf([application(21, 'WITHDRAWN')]);
      return fail(409, '이미 처리된 지원입니다');
    });
    render(<RecruitmentDetailPage />);
    await screen.findByText('지원자1');
    await act(async () => { (globalThis as unknown as { __io: { trigger: () => void } }).__io.trigger(); });
    fireEvent.click(await screen.findByRole('button', { name: '지원자21 수락' }));
    expect(await screen.findByText('철회됨')).toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent('이미 처리된 지원입니다');
    expect(screen.getByText('지원자1')).toBeInTheDocument();
    expect(calls(POSTING)).toBe(2);
  });
});
