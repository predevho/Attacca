import type { ComponentType } from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';

const push = vi.fn();
const router = { push };
vi.mock('next/navigation', () => ({
  useRouter: () => router,
  useParams: () => ({ id: '3' }),
  useSearchParams: () => new URLSearchParams(),
}));
vi.mock('@/lib/chat/stompClient', () => ({
  createChatSocket: () => ({ connect: vi.fn(), subscribeRoom: () => () => {}, send: vi.fn(), disconnect: vi.fn() }),
}));
const reloadPage = vi.fn();
vi.mock('@/lib/reloadPage', () => ({ reloadPage: () => reloadPage() }));

import AdminPage from '@/app/admin/page';
import AdminNoticesPage from '@/app/admin/notices/page';
import AdminVerifiedPerformersPage from '@/app/admin/verified-performers/page';
import ChatListPage from '@/app/chat/page';
import ChatNewPage from '@/app/chat/new/page';
import ChatRoomPage from '@/app/chat/[id]/page';
import FeedPage from '@/app/feed/page';
import FeedNewPage from '@/app/feed/new/page';
import FeedDetailPage from '@/app/feed/[id]/page';
import NewPerformancePage from '@/app/performances/new/page';
import EditPerformancePage from '@/app/performances/[id]/edit/page';
import NewRecruitmentPage from '@/app/recruitments/new/page';
import EditRecruitmentPage from '@/app/recruitments/[id]/edit/page';
import MyApplicationsPage from '@/app/recruitments/applications/me/page';
import VerifiedPerformerPage from '@/app/verified-performer/page';
import ProfilePage from '@/app/profile/page';
import AccountPage from '@/app/profile/account/page';
import FollowingPage from '@/app/profile/following/page';
import BlocksPage from '@/app/profile/blocks/page';
import FollowersPage from '@/app/profile/followers/page';

/** 로그인이 있어야 쓰는 화면 전부. 새 화면을 만들면 여기에 추가한다. */
const MEMBER_PAGES: [string, ComponentType][] = [
  ['관리', AdminPage],
  ['관리 공지', AdminNoticesPage],
  ['관리 인증 심사', AdminVerifiedPerformersPage],
  ['채팅 목록', ChatListPage],
  ['새 대화', ChatNewPage],
  ['채팅방', ChatRoomPage],
  ['피드', FeedPage],
  ['팔로잉', FollowingPage],
  ['팔로워', FollowersPage],
  ['차단한 회원', BlocksPage],
  ['피드 작성', FeedNewPage],
  ['피드 상세', FeedDetailPage],
  ['공연 등록', NewPerformancePage],
  ['공연 수정', EditPerformancePage],
  ['공고 등록', NewRecruitmentPage],
  ['공고 수정', EditRecruitmentPage],
  ['내 지원 현황', MyApplicationsPage],
  ['인증 연주자', VerifiedPerformerPage],
  ['내 프로필', ProfilePage],
  ['계정 설정', AccountPage],
];

// lib/api를 목으로 바꾸지 않고 fetch만 바꾼다. 상태 코드가 화면까지 전달되는 것까지 함께 확인하기 위해서다.
const fetchMock = vi.fn();
const respond = (status: number, message: string) => {
  fetchMock.mockImplementation(async () => new Response(JSON.stringify({ ok: false, data: null, message }), { status }));
};

beforeEach(() => {
  window.history.replaceState(null, '', '/here?tab=1');
  push.mockReset();
  reloadPage.mockReset();
  fetchMock.mockReset();
  vi.stubGlobal('fetch', fetchMock);
});

describe.each(MEMBER_PAGES)('%s 화면의 로그인 확인', (_name, Page) => {
  it('로그인이 끝났으면(401) 로그인 화면으로 보내고, 로그인하면 돌아오게 한다', async () => {
    respond(401, '로그인이 필요합니다.');
    render(<Page />);
    await waitFor(() => expect(push).toHaveBeenCalledWith('/login?next=%2Fhere%3Ftab%3D1'));
  });

  it('서버 오류(502)면 이동하지 않고 다시 시도하게 한다', async () => {
    respond(502, '서버에 연결할 수 없습니다.');
    render(<Page />);
    fireEvent.click(await screen.findByRole('button', { name: '다시 시도' }));
    expect(reloadPage).toHaveBeenCalledTimes(1);
    expect(push).not.toHaveBeenCalled();
  });

  it('인터넷이 끊겨도 이동하지 않고 다시 시도하게 한다', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));
    render(<Page />);
    expect(await screen.findByRole('button', { name: '다시 시도' })).toBeInTheDocument();
    expect(push).not.toHaveBeenCalled();
  });
});
