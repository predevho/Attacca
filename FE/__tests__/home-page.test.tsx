import { part } from './helpers/recruitment';
import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const getBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (p: string) => getBff(p) }));
const reloadPage = vi.fn();
vi.mock('@/lib/reloadPage', () => ({ reloadPage: () => reloadPage() }));

import HomePage from '@/app/page';

const page = <T,>(content: T[]) => ({ ok: true, status: 200, data: { content, page: 0, number: 0, size: 20, totalElements: content.length, totalPages: 1, first: true, last: true } });
const cursorPage = (items: unknown[]) => ({ ok: true, status: 200, data: { items, nextCursor: null } });
const FAILED = { ok: false, status: 502, message: 'x' };
const GUEST = { ok: false, status: 401, message: 'x' };
const MEMBER = { ok: true, status: 200, data: { id: 9, nickname: '나', role: 'USER', verified: false } };
const performance = (id: number, performedAt: string, title = `공연${id}`) => ({
  id, organizer: { nickname: '주최', verified: true }, title, description: null, performedAt, venue: '홀', program: null,
  ticketInfo: null, ticketUrl: null, posterImageUrl: null, cancellation: null, previousSchedules: [], createdAt: '2026-12-01T00:00:00',
});
const notice = (id: number) => ({ id, type: 'NOTICE', title: `공지${id}`, content: '', scheduledAt: null, place: null, coverImageUrl: null, createdAt: '', sourceName: null, sourceUrl: null });
const post = (id: number) => ({ id, author: null, content: `글${id}`, likeCount: 3, commentCount: 2, createdAt: '2026-12-30T10:00:00' });
const room = (id: number, unreadCount: number) => ({
  id, type: 'DIRECT', displayName: `상대${id}`, members: [], participantCount: 2, unreadCount, lastMessageAt: null,
  lastMessage: { content: '안녕', senderId: 2, senderNickname: 'x', createdAt: '2026-12-30T10:00:00' },
});
const posting = { id: 5, author: { nickname: '글쓴이', verified: false }, title: '비올라 구합니다', description: null, parts: [part('VIOLA', 1)], full: false, region: null, payType: null, location: null, fee: null, deadline: null, status: 'OPEN', closed: false, createdAt: '', updatedAt: '' };

let replies: Record<string, unknown>;
const called = (part: string) => getBff.mock.calls.filter(([p]) => p.includes(part)).length;

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true, now: new Date('2026-12-30T12:00:00+09:00') });
  vi.clearAllMocks();
  replies = {
    identity: GUEST,
    'scope=UPCOMING': cursorPage([performance(1, '2026-12-31T19:30:00'), performance(2, '2027-01-03T17:00:00'), performance(3, '2027-01-09T17:00:00')]),
    'scope=PAST': cursorPage([performance(8, '2026-11-01T19:30:00', '가을 연주회')]),
    'notices?': page([]),
    'sort=LATEST': page([post(1)]),
    'sort=POPULAR': page([post(2)]),
    calendar: { ok: true, status: 200, data: [] },
    'chat/rooms': cursorPage([room(1, 0), room(2, 4)]),
    recruitments: { ok: true, status: 200, data: { items: [posting], nextCursor: null } },
  };
  getBff.mockImplementation(async (p: string) => replies[Object.keys(replies).find((key) => p.includes(key)) ?? ''] ?? { ok: true, status: 200, data: { instruments: [] } });
});
afterEach(() => vi.useRealTimers());

const show = async () => { render(<HomePage />); await act(async () => { await vi.advanceTimersByTimeAsync(0); }); };
const section = (name: string) => within(screen.getByRole('region', { name }));

describe('홈의 공연', () => {
  it('가장 가까운 한 편을 먼저, 나머지는 달마다 묶어 보인다', async () => {
    await show();
    const performances = section('다가오는 공연');
    expect(performances.getAllByRole('heading', { level: 3 }).map((h) => h.textContent)).toEqual(['공연1', '공연2', '공연3']);
    expect(performances.getByText('12월 31일')).toBeInTheDocument();
    expect(performances.getByText('내일')).toBeInTheDocument();
    expect(performances.getByText('2027년 1월')).toBeInTheDocument();
    expect(called('scope=PAST')).toBe(0);
  });

  it('예정된 공연이 없을 때만 지난 공연을, 지난 공연이라고 밝히고 보인다', async () => {
    replies['scope=UPCOMING'] = cursorPage([]);
    await show();
    expect(section('지난 공연').getByRole('link', { name: '가을 연주회' })).toBeInTheDocument();
    expect(section('지난 공연').getByRole('link', { name: '지난 공연 전체 보기' })).toHaveAttribute('href', '/performances?scope=past');
  });

  it('조회 실패를 지난 공연으로 덮지 않는다', async () => {
    replies['scope=UPCOMING'] = FAILED;
    await show();
    expect(section('다가오는 공연').getByRole('alert')).toHaveTextContent('공연을 불러오지 못했습니다');
    expect(called('scope=PAST')).toBe(0);
  });

  it('하나도 없으면 없다고 알린다', async () => {
    replies['scope=UPCOMING'] = cursorPage([]);
    replies['scope=PAST'] = cursorPage([]);
    await show();
    expect(screen.getByText('아직 등록된 공연이 없습니다')).toBeInTheDocument();
  });
});

describe('홈의 공지', () => {
  it('첫 공지만 보이고 나머지는 펼친다', async () => {
    replies['notices?'] = page([notice(1), notice(2), notice(3)]);
    await show();
    const notices = section('공지');
    expect(notices.getByRole('link', { name: '공지1' })).toHaveAttribute('href', '/notices/1');
    expect(notices.queryByRole('link', { name: '공지2' })).not.toBeInTheDocument();
    fireEvent.click(notices.getByRole('button', { name: '2건 더' }));
    expect(notices.getByRole('link', { name: '공지2' })).toBeInTheDocument();
    expect(notices.getByRole('button', { name: '접기' })).toHaveAttribute('aria-expanded', 'true');
  });

  it('공지가 없으면 칸이 없다', async () => {
    await show();
    expect(screen.queryByRole('region', { name: '공지' })).not.toBeInTheDocument();
  });
});

describe('비회원과 회원', () => {
  it('비회원에게는 소개와 새 구인을 보이고 회원용 주소를 부르지 않는다', async () => {
    await show();
    expect(screen.getByText(/클래식 연주자들의 자리/)).toBeInTheDocument();
    expect(screen.getByText(/로그인하면 볼 수 있습니다/)).toBeInTheDocument();
    expect(called('chat/rooms')).toBe(0);
    expect(called('/api/bff/public/recruitments')).toBe(1);
    expect(section('새 구인').getByRole('link', { name: '비올라 구합니다' })).toHaveAttribute('href', '/recruitments/5');
  });

  it('회원에게는 안 읽은 대화와 새 구인을 보이고 소개는 숨긴다', async () => {
    replies.identity = MEMBER;
    await show();
    expect(section('안 읽은 대화').getAllByRole('listitem')).toHaveLength(1);
    expect(section('안 읽은 대화').getByRole('link', { name: /상대2/ })).toHaveAttribute('href', '/chat/2');
    expect(section('새 구인').getByRole('heading', { level: 3, name: '비올라 구합니다' })).toBeInTheDocument();
    expect(screen.queryByText(/클래식 연주자들의 자리/)).not.toBeInTheDocument();
    expect(screen.getByText('12월 30일 수요일')).toBeInTheDocument();
  });

  it('다 읽었으면 대화 칸을 숨기고, 대화를 못 읽었으면 숨기지 않고 알린다', async () => {
    replies.identity = MEMBER;
    replies['chat/rooms'] = cursorPage([room(1, 0)]);
    const { unmount } = render(<HomePage />);
    await act(async () => { await vi.advanceTimersByTimeAsync(0); });
    expect(screen.queryByRole('region', { name: '안 읽은 대화' })).not.toBeInTheDocument();
    unmount();
    replies['chat/rooms'] = FAILED;
    await show();
    expect(section('안 읽은 대화').getByRole('alert')).toBeInTheDocument();
  });

  it('신원 조회가 실패하면(5xx) 비회원으로 단정하지 않는다', async () => {
    replies.identity = FAILED;
    await show();
    expect(screen.queryByText(/로그인하면 볼 수 있습니다/)).not.toBeInTheDocument();
    expect(called('chat/rooms')).toBe(0);
  });
});

describe('홈의 피드', () => {
  it('최신과 인기를 바꿔 읽는다', async () => {
    await show();
    fireEvent.click(screen.getByRole('button', { name: '인기' }));
    expect(await screen.findByRole('link', { name: /글2$/ })).toHaveAttribute('href', '/feed/2');
    expect(screen.getByRole('button', { name: '인기' })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.queryByText('글1')).not.toBeInTheDocument();
  });

  it('인기 글이 없으면 기준을 알려 준다', async () => {
    replies['sort=POPULAR'] = page([]);
    await show();
    fireEvent.click(screen.getByRole('button', { name: '인기' }));
    expect(await screen.findByText(/최근 30일/)).toBeInTheDocument();
  });
});

describe('홈의 실패', () => {
  it('한 칸만 실패하면 그 칸만 다시 읽는다', async () => {
    replies['sort=LATEST'] = FAILED;
    await show();
    const before = called('scope=UPCOMING');
    replies['sort=LATEST'] = page([post(1)]);
    fireEvent.click(section('피드').getByRole('button', { name: '글 다시 시도' }));
    expect(await screen.findByRole('link', { name: /글1$/ })).toBeInTheDocument();
    expect(called('scope=UPCOMING')).toBe(before);
  });

  it('모두 실패하면 단추 하나로 전부 다시 읽고, 화면을 새로 열지 않는다', async () => {
    const normal = replies;
    replies = { identity: GUEST, bff: FAILED };
    await show();
    const retry = screen.getByRole('button', { name: '다시 시도' });
    replies = normal;
    fireEvent.click(retry);
    expect(await screen.findByRole('link', { name: '공연1' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /글1$/ })).toBeInTheDocument();
    expect(reloadPage).not.toHaveBeenCalled();
  });
});

describe('회원이거나 신원을 모를 때의 실패', () => {
  const failPublic = () => ['scope=UPCOMING', 'notices?', 'sort=LATEST', 'calendar', 'recruitments'].forEach((key) => { replies[key] = FAILED; });

  it('공개 조회가 모두 실패해도 회원의 대화는 남긴다', async () => {
    replies.identity = MEMBER;
    failPublic();
    await show();
    expect(screen.getByRole('region', { name: '안 읽은 대화' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '공연 다시 시도' })).toBeInTheDocument();
  });

  it('신원까지 실패했으면 전체 다시 시도로 회원 칸도 돌아온다', async () => {
    const normal = { ...replies, identity: MEMBER };
    replies = { bff: FAILED };
    await show();
    replies = normal;
    fireEvent.click(screen.getByRole('button', { name: '다시 시도' }));
    expect(await screen.findByRole('region', { name: '안 읽은 대화' })).toBeInTheDocument();
  });

  it('신원만 실패했으면 그것만 다시 읽을 수 있다', async () => {
    replies.identity = FAILED;
    await show();
    replies.identity = MEMBER;
    fireEvent.click(screen.getByRole('button', { name: '회원 정보 다시 시도' }));
    expect(await screen.findByRole('region', { name: '안 읽은 대화' })).toBeInTheDocument();
  });
});

describe('켜 둔 채 날이 바뀔 때', () => {
  it('다가오는 공연을 다시 읽어 끝난 공연을 내린다', async () => {
    vi.setSystemTime(new Date('2026-12-31T23:59:30+09:00'));
    await show();
    expect(screen.getByRole('link', { name: '공연1' })).toBeInTheDocument();
    replies['scope=UPCOMING'] = cursorPage([performance(2, '2027-01-03T17:00:00')]);
    await act(async () => { await vi.advanceTimersByTimeAsync(60_000); });
    expect(screen.queryByRole('link', { name: '공연1' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: '공연2' })).toBeInTheDocument();
  });

  it('옮긴 달은 자정이 지나도 그대로다', async () => {
    vi.setSystemTime(new Date('2026-12-31T23:59:30+09:00'));
    await show();
    fireEvent.click(screen.getByRole('button', { name: '이전 달' }));
    await act(async () => { await vi.advanceTimersByTimeAsync(60_000); });
    expect(screen.getByText('2026년 11월')).toBeInTheDocument();
  });
});

describe('홈의 달력', () => {
  it('한국의 이번 달을 읽고, 옮긴 달은 자정이 지나 달이 바뀌어도 유지한다', async () => {
    vi.setSystemTime(new Date('2026-12-31T14:58:30Z')); // 한국은 12월 31일 23시 58분 30초
    await show();
    expect(called(encodeURIComponent('2026-12-01T00:00:00'))).toBe(1);
    await act(async () => { await vi.advanceTimersByTimeAsync(120_000); });
    expect(screen.getByText('2027년 1월', { selector: 'p.tabular-nums' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: '다음 달' }));
    await act(async () => { await vi.advanceTimersByTimeAsync(60_000); });
    expect(screen.getByText('2027년 2월')).toBeInTheDocument();
  });
});
