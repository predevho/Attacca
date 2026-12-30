import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, waitFor, fireEvent, within } from '@testing-library/react';

const push = vi.fn();
const replace = vi.fn();
let pathname = '/feed';
vi.mock('next/navigation', () => ({
  useRouter: () => ({ push, replace, refresh: vi.fn() }),
  usePathname: () => pathname,
}));

const getBff = vi.fn();
const postBff = vi.fn();
vi.mock('@/lib/api', () => ({
  // 종이 읽는 수는 notification-bell.test.tsx에서 본다.
  getBff: (path: string, ...a: unknown[]) => (path.includes('unread-count') ? Promise.resolve({ ok: false }) : getBff(path, ...a)),
  peekBff: async () => null,
  postBff: (...a: unknown[]) => postBff(...a),
}));

const reloadPage = vi.fn();
vi.mock('@/lib/reloadPage', () => ({ reloadPage: () => reloadPage() }));

import { Header } from '@/components/layout/Header';
import { ThemeProvider } from '@/components/theme/ThemeProvider';
import { likeStore } from '@/lib/feed/likeStore';

const ME = { id: 1, nickname: '스모크1', role: 'USER', verified: true };

beforeEach(() => {
  vi.clearAllMocks();
  pathname = '/feed';
  getBff.mockResolvedValue({ ok: true, data: ME, message: null });
  postBff.mockResolvedValue({ ok: true, message: null });
});

/** 계정 메뉴를 연다. 닉네임·관리·로그아웃은 이 안에 있다. */
async function openMenu() {
  const button = await screen.findByRole('button', { name: '스모크1 계정 메뉴' });
  fireEvent.click(button);
  return button;
}

describe('Header', () => {
  it('도메인 링크 4개와 계정 메뉴를 보여준다', async () => {
    render(<Header />);
    expect(await screen.findByRole('link', { name: '피드' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '공연' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '구인' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '채팅' })).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: '스모크1 계정 메뉴' })).toHaveAttribute('aria-expanded', 'false');
  });

  it('현재 경로의 링크에 aria-current를 붙인다', async () => {
    pathname = '/recruitments/3/edit';
    render(<Header />);
    const active = await screen.findByRole('link', { name: '구인' });
    expect(active).toHaveAttribute('aria-current', 'page');
    expect(screen.getByRole('link', { name: '피드' })).not.toHaveAttribute('aria-current');
  });

  it('인증 회원에게 인증 뱃지를 보여준다', async () => {
    render(<Header />);
    await openMenu();
    expect(screen.getByRole('img', { name: '인증 연주자' })).toBeInTheDocument();
  });

  it('ADMIN에게만 관리 허브 링크를 보여준다', async () => {
    getBff.mockResolvedValue({ ok: true, data: { ...ME, role: 'ADMIN' }, message: null });
    render(<Header />);
    await openMenu();

    expect(await screen.findByRole('link', { name: '관리' })).toHaveAttribute('href', '/admin');
    expect(screen.queryByRole('link', { name: '공지' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: '인증심사' })).not.toBeInTheDocument();
  });

  it('관리자 화면에서는 관리 링크를 활성 상태로 표시한다', async () => {
    pathname = '/admin/notices';
    getBff.mockResolvedValue({ ok: true, data: { ...ME, role: 'ADMIN' }, message: null });
    render(<Header />);
    await openMenu();

    const management = await screen.findByRole('link', { name: '관리' });
    expect(management).toHaveAttribute('aria-current', 'page');
  });

  it('일반 회원에게는 어드민 화면 링크를 보여주지 않는다', async () => {
    render(<Header />);
    await openMenu();
    expect(screen.queryByRole('link', { name: '관리' })).not.toBeInTheDocument();
  });

  it('비로그인이면 로그인·회원가입을 보여준다', async () => {
    // 홈이 공개 랜딩이 되면서 바뀐 동작. 예전에는 아무것도 렌더하지 않아
    // 공개 홈에 헤더가 사라지고 로그인할 방법이 없었다.
    getBff.mockResolvedValue({ ok: false, message: '인증 필요' });
    render(<Header />);
    expect(await screen.findByRole('link', { name: '로그인' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '회원가입' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '로그아웃' })).not.toBeInTheDocument();
  });

  it('비로그인에게도 내비게이션은 그대로 보여준다', async () => {
    getBff.mockResolvedValue({ ok: false, message: '인증 필요' });
    render(<Header />);
    await screen.findByRole('link', { name: '로그인' });
    expect(screen.getByRole('link', { name: '홈' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '공연' })).toBeInTheDocument();
  });

  it('fetch가 reject해도 죽지 않고 비로그인으로 본다', async () => {
    getBff.mockRejectedValue(new Error('network'));
    render(<Header />);
    expect(await screen.findByRole('link', { name: '로그인' })).toBeInTheDocument();
  });

  it('로그인한 상태에서 서버 오류가 나도 로그아웃된 것처럼 바뀌지 않는다', async () => {
    pathname = '/';
    getBff.mockResolvedValue({ ok: true, data: ME, message: null });
    const view = render(<Header />);
    await screen.findByRole('button', { name: '스모크1 계정 메뉴' });

    pathname = '/feed';
    getBff.mockResolvedValue({ ok: false, status: 502, message: '서버 오류' });
    view.rerender(<Header />);
    await waitFor(() => expect(getBff).toHaveBeenCalledTimes(2));
    await new Promise((resolve) => setTimeout(resolve, 0));
    expect(screen.getByRole('button', { name: '스모크1 계정 메뉴' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: '로그인' })).not.toBeInTheDocument();
  });

  it('신원을 아직 모르는 동안에는 로그인도 로그아웃도 보여주지 않는다', () => {
    // 상태가 번갈아 번쩍이지 않도록 오른쪽만 비워 둔다.
    getBff.mockReturnValue(new Promise(() => {}));
    render(<Header />);
    expect(screen.queryByRole('link', { name: '로그인' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '로그아웃' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: '홈' })).toBeInTheDocument();
  });

  it('로그인 화면에서도 브랜드와 최소 내비게이션을 렌더링한다', async () => {
    pathname = '/login';
    getBff.mockResolvedValue({ ok: false, message: '인증 필요' });
    render(<Header />);
    expect(screen.getByRole('link', { name: 'Attacca' })).toHaveAttribute('href', '/');
    expect(screen.getByRole('link', { name: '홈' })).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: '로그인' })).toBeInTheDocument();
  });

  it('경로가 바뀌면 로그인 신원을 다시 읽는다', async () => {
    pathname = '/login';
    getBff.mockResolvedValue({ ok: false, message: '인증 필요' });
    const view = render(<Header />);
    await screen.findByRole('link', { name: '로그인' });

    pathname = '/';
    getBff.mockResolvedValue({ ok: true, data: ME, message: null });
    view.rerender(<Header />);

    expect(await screen.findByRole('button', { name: '스모크1 계정 메뉴' })).toBeInTheDocument();
    expect(getBff).toHaveBeenCalledTimes(2);
  });

  it('로그아웃하면 BFF를 호출하고 /login으로 보낸다', async () => {
    render(<Header />);
    await openMenu();
    fireEvent.click(await screen.findByRole('button', { name: '로그아웃' }));
    await waitFor(() => expect(postBff).toHaveBeenCalledWith('/api/bff/logout'));
    expect(replace).toHaveBeenCalledWith('/login');
    expect(screen.queryByRole('button', { name: '로그아웃' })).not.toBeInTheDocument();
  });

  it('방문자는 헤더에서 테마를 바꿀 수 있다', async () => {
    getBff.mockResolvedValue({ ok: false, status: 401, message: '로그인이 필요합니다.' });
    render(<Header />);
    expect(await screen.findByRole('button', { name: /라이트 테마/ })).toBeInTheDocument();
  });

  it('회원은 계정 메뉴에서 테마를 고르고, 고른 것이 표시된다', async () => {
    render(<ThemeProvider><Header /></ThemeProvider>);
    await openMenu();
    const group = screen.getByRole('group', { name: '화면 테마' });
    expect(within(group).getByRole('button', { name: '밝게' })).toHaveAttribute('aria-pressed', 'true');
    fireEvent.click(within(group).getByRole('button', { name: '어둡게' }));
    expect(within(group).getByRole('button', { name: '어둡게' })).toHaveAttribute('aria-pressed', 'true');
    expect(within(group).getByRole('button', { name: '밝게' })).toHaveAttribute('aria-pressed', 'false');
  });

  it('계정 메뉴는 Escape로 닫히고 초점이 버튼으로 돌아온다', async () => {
    render(<Header />);
    const button = await openMenu();
    screen.getByRole('link', { name: '내 프로필' }).focus();
    fireEvent.keyDown(document, { key: 'Escape' });
    expect(button).toHaveAttribute('aria-expanded', 'false');
    expect(screen.queryByRole('link', { name: '내 프로필' })).not.toBeInTheDocument();
    expect(button).toHaveFocus();
  });

  it('계정 메뉴는 바깥을 누르거나 초점이 벗어나거나 화면을 옮기면 닫힌다', async () => {
    const view = render(<Header />);
    const button = await openMenu();
    fireEvent.pointerDown(document.body);
    expect(button).toHaveAttribute('aria-expanded', 'false');

    fireEvent.click(button);
    fireEvent.blur(screen.getByRole('button', { name: '로그아웃' }), { relatedTarget: screen.getByRole('link', { name: 'Attacca' }) });
    expect(button).toHaveAttribute('aria-expanded', 'false');

    fireEvent.click(button);
    pathname = '/profile';
    view.rerender(<Header />);
    await waitFor(() => expect(screen.getByRole('button', { name: '스모크1 계정 메뉴' })).toHaveAttribute('aria-expanded', 'false'));
  });
});

describe('좋아요 기록과 계정', () => {
  const LIKED = { id: 3, likeCount: 0, likedByMe: false };
  beforeEach(async () => {
    likeStore.clear();
    likeStore.belongsTo(1);
    likeStore.toggle('post', LIKED, 1);
    await waitFor(() => expect(likeStore.get('post', 3)?.sending).toBe(false));
  });

  it('같은 회원이면 남기고, 다른 회원으로 바뀌면 버린다', async () => {
    const { rerender } = render(<Header />);
    await screen.findByRole('button', { name: '스모크1 계정 메뉴' });
    expect(likeStore.get('post', 3)).toBeDefined();
    getBff.mockResolvedValue({ ok: true, data: { ...ME, id: 2, nickname: '다른이' }, message: null });
    pathname = '/chat';
    rerender(<Header />);
    await screen.findByRole('button', { name: '다른이 계정 메뉴' });
    expect(likeStore.get('post', 3)).toBeUndefined();
  });

  it('로그아웃하면 버린다', async () => {
    render(<Header />);
    await openMenu();
    fireEvent.click(screen.getByRole('button', { name: '로그아웃' }));
    expect(likeStore.get('post', 3)).toBeUndefined();
    await waitFor(() => expect(replace).toHaveBeenCalledWith('/login'));
  });
});

describe('다른 탭에서 계정이 바뀔 때', () => {
  const setItem = vi.fn();
  let stored: string | null;
  const change = (newValue: string | null, key = 'attacca:member') => window.dispatchEvent(new StorageEvent('storage', { key, newValue }));

  beforeEach(() => {
    stored = '1';
    vi.stubGlobal('localStorage', { getItem: () => stored, setItem, removeItem: vi.fn() });
    likeStore.clear();
    likeStore.belongsTo(1);
    likeStore.toggle('post', { id: 3, likedByMe: false, likeCount: 0 }, 1);
  });
  afterEach(() => vi.unstubAllGlobals());

  const show = async () => { render(<Header />); await screen.findByRole('button', { name: '스모크1 계정 메뉴' }); };

  it('로그인한 회원을 알리고, 같은 회원이나 다른 설정의 변경은 넘어간다', async () => {
    await show();
    expect(setItem).toHaveBeenCalledWith('attacca:member', '1');
    change('1');
    change(null, 'attacca-theme');
    expect(reloadPage).not.toHaveBeenCalled();
    expect(likeStore.get('post', 3)).toBeDefined();
  });

  it.each([['다른 회원으로 로그인', '2'], ['로그아웃', null]])('%s하면 좋아요 기록을 버리고 화면을 한 번 다시 불러온다', async (_name, value) => {
    await show();
    change(value);
    change(value);
    expect(reloadPage).toHaveBeenCalledTimes(1);
    expect(likeStore.get('post', 3)).toBeUndefined();
  });

  it('알림을 놓쳤어도 탭으로 돌아오면 알아챈다', async () => {
    await show();
    document.dispatchEvent(new Event('visibilitychange'));
    expect(reloadPage).not.toHaveBeenCalled();
    stored = '2';
    document.dispatchEvent(new Event('visibilitychange'));
    expect(reloadPage).toHaveBeenCalledTimes(1);
  });

  it('비로그인 화면은 그대로 둔다. 적던 로그인 정보를 지우지 않는다', async () => {
    getBff.mockResolvedValue({ ok: false, status: 401, data: null, message: 'x' });
    render(<Header />);
    await screen.findByRole('link', { name: '로그인' });
    change('2');
    expect(reloadPage).not.toHaveBeenCalled();
  });
});
