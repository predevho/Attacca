import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

const { getBff, postBff, putBff, deleteBff, push } = vi.hoisted(() => ({ push: vi.fn(), getBff: vi.fn(), postBff: vi.fn(), putBff: vi.fn(), deleteBff: vi.fn() }));
vi.mock('@/lib/api', () => ({ getBff, postBff, putBff, deleteBff }));
vi.mock('next/navigation', () => ({ useParams: () => ({ id: '7' }), useRouter: () => ({ back: vi.fn(), push }) }));

import MemberPage from '@/app/members/[id]/page';
import { MemberLink } from '@/components/ui/MemberLink';
import { PublicProfileConsent } from '@/components/verification/PublicProfileConsent';
import type { Application } from '@/lib/verification/types';

const PROFILE = { id: 7, nickname: '첼로켜는사람', verified: true, instruments: [{ code: 'CELLO', label: '첼로' }], bio: '실내악을 합니다', profileImageUrl: null };
const ok = (data: unknown) => ({ ok: true, status: 200, data, message: null });
const fail = (status: number) => ({ ok: false, status, data: null, message: null });

function answer(me: unknown, profile: unknown, follow: unknown = ok({ following: false }), block: unknown = ok({ blocked: false })) {
  getBff.mockImplementation(async (path: string) => (path.endsWith('/identity') ? me : path.endsWith('/follow') ? follow : path.endsWith('/block') ? block : profile));
}

beforeEach(() => vi.clearAllMocks());

describe('프로필에서 메시지 보내기', () => {
  const open = async () => {
    answer(ok({ id: 1 }), ok(PROFILE));
    render(<MemberPage />);
    await userEvent.click(await screen.findByRole('button', { name: '메시지' }));
  };

  it('1:1 방을 열어 그 방으로 간다', async () => {
    postBff.mockResolvedValue(ok({ id: 31 }));
    await open();
    expect(postBff).toHaveBeenCalledExactlyOnceWith('/api/bff/chat/rooms', { type: 'DIRECT', participantIds: [7] }, 1);
    expect(push).toHaveBeenCalledExactlyOnceWith('/chat/31');
  });

  it('보낼 수 없는 회원이면 서버가 알려 준 말을 보인다', async () => {
    postBff.mockResolvedValue({ ok: false, status: 422, message: '지금은 이 회원에게 메시지를 보낼 수 없습니다.' });
    await open();
    expect(await screen.findByRole('alert')).toHaveTextContent('지금은 이 회원에게 메시지를 보낼 수 없습니다.');
    expect(push).not.toHaveBeenCalled();
    expect(screen.getByRole('button', { name: '메시지' })).toBeEnabled();
  });

  it('내가 차단한 회원에게는 메시지 단추가 없다', async () => {
    answer(ok({ id: 1 }), ok(PROFILE), ok({ following: false }), ok({ blocked: true }));
    render(<MemberPage />);
    await screen.findByRole('button', { name: '차단 해제' });
    expect(screen.queryByRole('button', { name: '메시지' })).not.toBeInTheDocument();
  });
});

describe('다른 회원의 프로필', () => {
  it('비회원은 공개 경로로 읽는다', async () => {
    answer(fail(401), ok(PROFILE));
    render(<MemberPage />);
    expect(await screen.findByRole('heading', { name: /첼로켜는사람/ })).toBeInTheDocument();
    expect(screen.getByText('첼로', { selector: 'p' })).toBeInTheDocument();
    expect(screen.getByText('실내악을 합니다')).toBeInTheDocument();
    expect(getBff).toHaveBeenLastCalledWith('/api/bff/public/members/7/profile');
    expect(screen.queryByRole('link', { name: '내 프로필 관리' })).not.toBeInTheDocument();
  });

  it('회원은 회원 경로로 읽고, 내 프로필이면 관리 화면으로 갈 수 있다', async () => {
    answer(ok({ id: 7 }), ok({ ...PROFILE, instruments: [], bio: ' ' }));
    render(<MemberPage />);
    expect(await screen.findByRole('link', { name: '내 프로필 관리' })).toHaveAttribute('href', '/profile');
    expect(screen.getByText('아직 소개를 적지 않았습니다.')).toBeInTheDocument();
    expect(getBff).toHaveBeenLastCalledWith('/api/bff/members/7/profile', 7);
    expect(screen.queryByRole('button', { name: /팔로우/ })).not.toBeInTheDocument();
  });

  it('볼 수 없으면 비회원에게만 로그인을 권한다', async () => {
    answer(fail(401), fail(404));
    const guest = render(<MemberPage />);
    expect(await screen.findByRole('link', { name: '로그인' })).toHaveAttribute('href', '/login?next=%2Fmembers%2F7');
    guest.unmount();

    answer(ok({ id: 1 }), fail(404));
    render(<MemberPage />);
    expect(await screen.findByText('볼 수 없는 프로필입니다.')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: '로그인' })).not.toBeInTheDocument();
  });

  it('로그인했는지 확인하지 못했으면 로그인을 권하지 않고 다시 확인한다', async () => {
    answer(fail(502), fail(404));
    render(<MemberPage />);
    const retry = await screen.findByRole('button', { name: '다시 시도' });
    expect(screen.queryByRole('link', { name: '로그인' })).not.toBeInTheDocument();
    answer(ok({ id: 1 }), ok(PROFILE));
    await userEvent.click(retry);
    expect(await screen.findByRole('heading', { name: /첼로켜는사람/ })).toBeInTheDocument();
    expect(getBff).toHaveBeenCalledWith('/api/bff/members/7/profile', 1);
  });

  it('로그인했는지 확인하지 못해도 공개된 프로필은 보인다', async () => {
    answer(fail(502), ok(PROFILE));
    render(<MemberPage />);
    expect(await screen.findByRole('heading', { name: /첼로켜는사람/ })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: '로그인하고 팔로우' })).not.toBeInTheDocument();
  });

  it('서버 오류는 없는 프로필로 보이지 않고 다시 시도할 수 있다', async () => {
    answer(ok({ id: 1 }), fail(502));
    render(<MemberPage />);
    const retry = await screen.findByRole('button', { name: '다시 시도' });
    answer(ok({ id: 1 }), ok(PROFILE));
    await userEvent.click(retry);
    expect(await screen.findByRole('heading', { name: /첼로켜는사람/ })).toBeInTheDocument();
  });
});

describe('팔로우 단추', () => {
  const FOLLOW = { name: '첼로켜는사람 님 팔로우' };
  const FOLLOWING = { name: '첼로켜는사람 님 팔로잉, 누르면 취소' };

  it('비회원은 로그인한 뒤 이 프로필로 돌아온다', async () => {
    answer(fail(401), ok(PROFILE));
    render(<MemberPage />);
    expect(await screen.findByRole('link', { name: '로그인하고 팔로우' })).toHaveAttribute('href', '/login?next=%2Fmembers%2F7');
  });

  it('팔로우하고 취소한다. 보내는 동안에는 다시 누를 수 없다', async () => {
    answer(ok({ id: 1 }), ok(PROFILE));
    let done!: (v: unknown) => void;
    putBff.mockReturnValue(new Promise((resolve) => { done = resolve; }));
    deleteBff.mockResolvedValue(ok({ following: false }));
    render(<MemberPage />);
    await userEvent.click(await screen.findByRole('button', FOLLOW));
    expect(screen.getByRole('button', FOLLOW)).toBeDisabled();
    done(ok({ following: true }));
    await userEvent.click(await screen.findByRole('button', FOLLOWING));
    expect(await screen.findByRole('button', FOLLOW)).toBeEnabled();
    expect(putBff).toHaveBeenCalledExactlyOnceWith('/api/bff/members/7/follow', undefined, 1);
    expect(deleteBff).toHaveBeenCalledExactlyOnceWith('/api/bff/members/7/follow', 1);
  });

  it('이미 팔로우했으면 팔로잉으로 보인다', async () => {
    answer(ok({ id: 1 }), ok(PROFILE), ok({ following: true }));
    render(<MemberPage />);
    expect(await screen.findByRole('button', FOLLOWING)).toHaveTextContent('팔로잉');
  });

  it('상태를 읽지 못하면 팔로우하지 않은 것처럼 보이지 않고 다시 확인하게 한다', async () => {
    answer(ok({ id: 1 }), ok(PROFILE), fail(502));
    render(<MemberPage />);
    const again = await screen.findByRole('button', { name: '팔로우 여부 다시 확인' });
    expect(screen.queryByRole('button', FOLLOW)).not.toBeInTheDocument();
    answer(ok({ id: 1 }), ok(PROFILE), ok({ following: true }));
    await userEvent.click(again);
    expect(await screen.findByRole('button', FOLLOWING)).toBeInTheDocument();
  });

  it('처리된 뒤 응답만 잃었으면 서버의 상태를 다시 읽어 보인다', async () => {
    answer(ok({ id: 1 }), ok(PROFILE));
    putBff.mockImplementation(async () => { answer(ok({ id: 1 }), ok(PROFILE), ok({ following: true })); return { ok: false, message: 'x' }; });
    render(<MemberPage />);
    await userEvent.click(await screen.findByRole('button', FOLLOW));
    expect(await screen.findByRole('button', FOLLOWING)).toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent('지금 상태를 다시 확인했습니다');
  });

  it('거절되면 이유를 알리고 상태를 바꾸지 않는다', async () => {
    answer(ok({ id: 1 }), ok(PROFILE));
    putBff.mockResolvedValue(fail(404));
    render(<MemberPage />);
    await userEvent.click(await screen.findByRole('button', FOLLOW));
    expect(await screen.findByRole('alert')).toHaveTextContent('반영하지 못했습니다');
    expect(screen.getByRole('button', FOLLOW)).toBeEnabled();
  });

  it('계정이 바뀌었으면 새 계정으로 다시 보내지 않고 누구인지부터 확인한다', async () => {
    answer(ok({ id: 1 }), ok(PROFILE));
    putBff.mockImplementation(async () => { answer(ok({ id: 2 }), ok(PROFILE), ok({ following: true })); return fail(409); });
    render(<MemberPage />);
    await userEvent.click(await screen.findByRole('button', FOLLOW));
    expect(await screen.findByRole('button', FOLLOWING)).toBeInTheDocument();
    expect(putBff).toHaveBeenCalledTimes(1);
    expect(getBff).toHaveBeenCalledWith('/api/bff/members/7/follow', 2);
  });

  it('프로필을 읽기 전에 계정이 바뀌었어도 새 계정으로 다시 읽는다', async () => {
    let member = 1;
    getBff.mockImplementation(async (path: string, account?: number) => {
      if (path.endsWith('/identity')) return ok({ id: member });
      if (account === 1) { member = 2; return fail(409); }
      return path.endsWith('/follow') ? ok({ following: false }) : path.endsWith('/block') ? ok({ blocked: false }) : ok(PROFILE);
    });
    render(<MemberPage />);
    expect(await screen.findByRole('button', FOLLOW)).toBeInTheDocument();
  });
});

describe('차단', () => {
  const FOLLOW = { name: '첼로켜는사람 님 팔로우' };
  const confirm = vi.fn();
  beforeEach(() => { confirm.mockReturnValue(true); vi.stubGlobal('confirm', confirm); });
  afterEach(() => vi.unstubAllGlobals());
  const chooseBlock = async () => {
    await userEvent.click(await screen.findByRole('button', { name: '첼로켜는사람 님 메뉴' }));
    await userEvent.click(screen.getByRole('button', { name: '차단' }));
  };

  it('확인하고 차단하면 팔로우 대신 해제를 보이고, 해제하면 끊긴 팔로우를 다시 읽는다', async () => {
    answer(ok({ id: 1 }), ok(PROFILE), ok({ following: true }));
    putBff.mockImplementation(async () => { answer(ok({ id: 1 }), ok(PROFILE), ok({ following: false }), ok({ blocked: true })); return ok({ blocked: true }); });
    deleteBff.mockImplementation(async () => { answer(ok({ id: 1 }), ok(PROFILE)); return ok({ blocked: false }); });
    render(<MemberPage />);
    await chooseBlock();
    const release = await screen.findByRole('button', { name: '차단 해제' });
    expect(screen.queryByRole('button', { name: /팔로/ })).not.toBeInTheDocument();
    expect(putBff).toHaveBeenCalledExactlyOnceWith('/api/bff/members/7/block', undefined, 1);
    await userEvent.click(release);
    expect(await screen.findByRole('button', FOLLOW)).toBeInTheDocument();
    expect(deleteBff).toHaveBeenCalledExactlyOnceWith('/api/bff/members/7/block', 1);
  });

  it('확인하지 않으면 보내지 않는다', async () => {
    confirm.mockReturnValue(false);
    answer(ok({ id: 1 }), ok(PROFILE));
    render(<MemberPage />);
    await chooseBlock();
    expect(putBff).not.toHaveBeenCalled();
  });

  it('실패하면 알리고 지금 상태를 다시 읽는다', async () => {
    answer(ok({ id: 1 }), ok(PROFILE));
    putBff.mockResolvedValue(fail(502));
    render(<MemberPage />);
    await chooseBlock();
    expect(await screen.findByRole('alert')).toHaveTextContent('차단하지 못했습니다');
    expect(await screen.findByRole('button', FOLLOW)).toBeInTheDocument();
  });

  it('차단했는지 읽지 못하면 팔로우 단추를 보이지 않고 다시 확인하게 한다', async () => {
    answer(ok({ id: 1 }), ok(PROFILE), ok({ following: false }), fail(502));
    render(<MemberPage />);
    const again = await screen.findByRole('button', { name: '상태 다시 확인' });
    expect(screen.queryByRole('button', FOLLOW)).not.toBeInTheDocument();
    answer(ok({ id: 1 }), ok(PROFILE));
    await userEvent.click(again);
    expect(await screen.findByRole('button', FOLLOW)).toBeInTheDocument();
  });
});

describe('MemberLink', () => {
  it.each([[{ id: null }], [{}], [{ id: 3, hasProfile: false }]])('%j이면 링크를 만들지 않는다', (member) => {
    render(<MemberLink member={member}>이름</MemberLink>);
    expect(screen.queryByRole('link')).not.toBeInTheDocument();
    expect(screen.getByText('이름')).toBeInTheDocument();
  });

  it('사진 링크는 화면 낭독기와 키보드에서 뺀다', () => {
    render(<><MemberLink member={{ id: 3 }} decorative>사진</MemberLink><MemberLink member={{ id: 3 }}>이름</MemberLink></>);
    expect(screen.getAllByRole('link')).toHaveLength(1);
    expect(screen.getByRole('link', { name: '이름' })).toHaveAttribute('href', '/members/3');
    expect(screen.getByText('사진')).toHaveAttribute('tabindex', '-1');
  });
});

describe('직접 지정된 회원의 프로필 공개', () => {
  const application = { id: 1, memberId: 7, status: 'APPROVED', agreedPublicProfile: false } as Application;

  it('동의하면 바뀐 상태를 알리고, 실패하면 이유를 보인다', async () => {
    const onAgreed = vi.fn();
    const agreed = { ...application, agreedPublicProfile: true };
    postBff.mockResolvedValueOnce(fail(503)).mockResolvedValueOnce(ok(agreed));
    render(<PublicProfileConsent memberId={7} application={application} onAgreed={onAgreed} />);
    await userEvent.click(screen.getByRole('button', { name: '동의하고 공개' }));
    expect(screen.getByRole('alert')).toBeInTheDocument();
    expect(onAgreed).not.toHaveBeenCalled();
    await userEvent.click(screen.getByRole('button', { name: '동의하고 공개' }));
    expect(onAgreed).toHaveBeenCalledWith(agreed);
    expect(postBff).toHaveBeenLastCalledWith('/api/bff/verified-performers/applications/1/public-profile-consent', undefined, 7);
  });

  it('이미 공개했으면 공개된 프로필로 연결한다', () => {
    render(<PublicProfileConsent memberId={7} application={{ ...application, agreedPublicProfile: true }} onAgreed={vi.fn()} />);
    expect(screen.getByRole('link', { name: '공개된 프로필 보기' })).toHaveAttribute('href', '/members/7');
  });
});
