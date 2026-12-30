import { describe, it, expect, vi, beforeEach } from 'vitest';
import { mockUploads, uploadFile } from './helpers/uploadMock';
import { act, render, screen, fireEvent, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

const push = vi.fn();
const router = { push };
vi.mock('next/navigation', () => ({ useRouter: () => router }));

const getBff = vi.fn();
const putBff = vi.fn();
vi.mock('@/lib/api', () => ({
  getBff: (path: string) => getBff(path),
  putBff: (...a: unknown[]) => putBff(...a),
}));
vi.mock('@/lib/uploads/uploadFile', (original) => mockUploads(original));

import ProfilePage from '@/app/profile/page';

const PROFILE = { instruments: ['VIOLIN'], bio: '첼로 좋아요', profileImageUrl: null };
const OPTIONS = { instruments: [{ code: 'VIOLIN', label: '바이올린' }, { code: 'CELLO', label: '첼로' }] };
const ME = { id: 1, nickname: '스모크1', role: 'USER', verified: true };
const ok = (data: unknown) => ({ ok: true, status: 200, data, message: null });
const FAILED = { ok: false, status: 502, message: '오류' };
let replies: Record<string, unknown>;

beforeEach(() => {
  vi.clearAllMocks();
  replies = { '/api/bff/me': ok(PROFILE), '/api/bff/profile-options': ok(OPTIONS), '/api/bff/me/identity': ok(ME), '/api/bff/members/me/follow-counts': ok({ following: 3, followers: 12 }) };
  getBff.mockImplementation(async (path: string) => replies[path]);
});

async function show() {
  render(<ProfilePage />);
  return screen.findByRole('button', { name: '프로필 수정' });
}
async function edit() {
  fireEvent.click(await show());
}
const fileInput = () => screen.getByLabelText(/사진|올리는 중/);
const pick = (file: File) => fireEvent.change(fileInput(), { target: { files: [file] } });
const png = () => new File(['x'], 'a.png', { type: 'image/png' });

describe('내 프로필 보기', () => {
  it('이름, 인증 표시, 악기, 소개를 보여준다', async () => {
    await show();
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('스모크1');
    expect(screen.getByRole('img', { name: '인증 연주자' })).toBeInTheDocument();
    expect(await screen.findByText('바이올린')).toBeInTheDocument();
    expect(screen.getByText('첼로 좋아요')).toBeInTheDocument();
  });

  it('팔로잉과 팔로워 수를 보이고 목록으로 연결한다', async () => {
    await show();
    expect(await screen.findByRole('link', { name: '팔로잉 3' })).toHaveAttribute('href', '/profile/following');
    expect(screen.getByRole('link', { name: '팔로워 12' })).toHaveAttribute('href', '/profile/followers');
  });

  it('수를 읽지 못해도 0명이라고 하지 않고 목록으로는 갈 수 있다', async () => {
    replies['/api/bff/members/me/follow-counts'] = FAILED;
    await show();
    expect(screen.getByRole('link', { name: '팔로잉' })).toHaveAttribute('href', '/profile/following');
  });

  it('인증되지 않은 회원에게는 표시를 붙이지 않는다', async () => {
    replies['/api/bff/me/identity'] = ok({ ...ME, verified: false });
    await show();
    expect(screen.queryByRole('img', { name: '인증 연주자' })).not.toBeInTheDocument();
  });

  it('악기도 소개도 없으면 한 번만 안내한다', async () => {
    replies['/api/bff/me'] = ok({ instruments: [], bio: '  ', profileImageUrl: null });
    await show();
    expect(screen.getByText('연주하는 악기와 소개를 아직 적지 않았습니다.')).toBeInTheDocument();
  });

  it('팔로우 목록, 내 지원, 인증, 계정 설정으로 가는 링크가 있고 탈퇴는 이 화면에 없다', async () => {
    await show();
    const links = screen.getAllByRole('link').map((link) => link.getAttribute('href'));
    expect(links).toEqual(['/profile/following', '/profile/followers', '/recruitments/applications/me', '/verified-performer', '/profile/account']);
    expect(screen.queryByRole('button', { name: '탈퇴하기' })).not.toBeInTheDocument();
  });

  it('프로필을 못 읽었으면 다시 읽을 수 있다', async () => {
    replies['/api/bff/me'] = FAILED;
    render(<ProfilePage />);
    const retry = await screen.findByRole('button', { name: '다시 시도' });
    replies['/api/bff/me'] = ok(PROFILE);
    fireEvent.click(retry);
    expect(await screen.findByText('첼로 좋아요')).toBeInTheDocument();
  });

  it('신원을 확인한 뒤 로그인이 끝났으면 로그인 화면으로 한 번만 보낸다', async () => {
    replies['/api/bff/me'] = { ok: false, status: 401, message: '로그인이 필요합니다.' };
    render(<ProfilePage />);
    await waitFor(() => expect(push).toHaveBeenCalledWith('/login'));
    expect(push).toHaveBeenCalledTimes(1);
  });

  it('악기 이름을 못 읽었으면 영어 코드 대신 다시 시도를 보여준다', async () => {
    replies['/api/bff/profile-options'] = FAILED;
    await show();
    const retry = await screen.findByRole('button', { name: '악기 이름 다시 시도' });
    expect(screen.queryByText('VIOLIN')).not.toBeInTheDocument();
    replies['/api/bff/profile-options'] = ok(OPTIONS);
    fireEvent.click(retry);
    expect(await screen.findByText('바이올린')).toBeInTheDocument();
  });
});

describe('프로필 수정', () => {
  it('수정을 시작하면 제목으로, 취소하면 수정 버튼으로 초점이 간다', async () => {
    await edit();
    expect(screen.getByRole('heading', { name: '프로필 수정' })).toHaveFocus();
    fireEvent.click(screen.getByRole('button', { name: '취소' }));
    expect(screen.getByRole('button', { name: '프로필 수정' })).toHaveFocus();
  });

  it('저장하면 바뀐 내용을 보여준다', async () => {
    putBff.mockResolvedValue(ok({ ...PROFILE, instruments: ['CELLO', 'VIOLIN'], bio: '수정됨' }));
    await edit();
    expect(screen.getByRole('button', { name: '바이올린' })).toHaveAttribute('aria-pressed', 'true');
    fireEvent.click(screen.getByRole('button', { name: '첼로' }));
    fireEvent.change(screen.getByLabelText('소개'), { target: { value: '수정됨' } });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await screen.findByRole('button', { name: '프로필 수정' });
    expect(screen.getByText('수정됨')).toBeInTheDocument();
    expect(screen.getByText('첼로 · 바이올린')).toBeInTheDocument();
    expect(putBff).toHaveBeenCalledWith('/api/bff/me/profile', { instruments: ['VIOLIN', 'CELLO'], bio: '수정됨' });
  });

  it('저장하는 동안 모든 칸을 잠그고, 실패하면 쓴 내용을 남긴다', async () => {
    let answer!: (value: unknown) => void;
    putBff.mockReturnValue(new Promise((resolve) => { answer = resolve; }));
    await edit();
    fireEvent.change(screen.getByLabelText('소개'), { target: { value: '새 소개' } });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    expect(screen.getByRole('button', { name: '저장 중' })).toBeDisabled();
    expect(screen.getByLabelText('소개')).toBeDisabled();
    await act(async () => answer({ ok: false, status: 502, message: '저장 실패' }));
    expect(screen.getByRole('alert')).toHaveTextContent('저장 실패');
    expect(screen.getByLabelText('소개')).toHaveValue('새 소개');
  });

  it('악기 10개 초과 선택은 막고 안내한다', async () => {
    replies['/api/bff/me'] = ok({ ...PROFILE, instruments: [] });
    replies['/api/bff/profile-options'] = ok({ instruments: Array.from({ length: 12 }, (_, i) => ({ code: `I${i}`, label: `악기${i}` })) });
    await edit();
    for (let i = 0; i < 11; i++) fireEvent.click(screen.getByRole('button', { name: `악기${i}` }));
    expect(screen.getByRole('alert')).toHaveTextContent('최대 10개까지 선택할 수 있습니다');
    expect(screen.getByRole('button', { name: '악기10' })).toHaveAttribute('aria-pressed', 'false');
  });

  it('악기 목록을 못 읽었으면 그것만 다시 읽고, 쓰던 소개는 남는다', async () => {
    replies['/api/bff/profile-options'] = FAILED;
    await edit();
    fireEvent.change(screen.getByLabelText('소개'), { target: { value: '쓰던 글' } });
    replies['/api/bff/profile-options'] = ok(OPTIONS);
    fireEvent.click(await screen.findByRole('button', { name: '악기 목록 다시 시도' }));
    expect(await screen.findByRole('button', { name: '바이올린' })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByLabelText('소개')).toHaveValue('쓰던 글');
  });
});

describe('사진 바꾸기', () => {
  it('Tab으로 사진 고르기에 갈 수 있다', async () => {
    (await show()).focus();
    await userEvent.tab();
    expect(screen.getByLabelText('사진 올리기')).toHaveFocus();
  });

  it('이미지가 아닌 파일은 올리지 않는다', async () => {
    await show();
    pick(new File(['x'], 'a.txt', { type: 'text/plain' }));
    expect(screen.getByRole('alert')).toHaveTextContent('JPG, PNG, WebP 이미지만 올릴 수 있습니다.');
    expect(uploadFile).not.toHaveBeenCalled();
  });

  it('올리지 못하면 이유를 알리고 지금 사진을 그대로 둔다', async () => {
    uploadFile.mockResolvedValue({ ok: false, status: 409, message: '파일이 아직 올라오지 않았습니다. 다시 올려 주세요.' });
    await show();
    pick(png());
    expect(await screen.findByRole('alert')).toHaveTextContent('파일이 아직 올라오지 않았습니다.');
    expect(putBff).not.toHaveBeenCalled();
    expect(screen.getByRole('button', { name: '프로필 수정' })).toBeEnabled();
  });

  it('올리는 동안 수정과 다른 사진을 막고, 끝나면 새 사진을 보여준다', async () => {
    let answer!: (value: unknown) => void;
    uploadFile.mockReturnValue(new Promise((resolve) => { answer = resolve; }));
    putBff.mockResolvedValue(ok({ profileImageUrl: '/new.png' }));
    await show();
    pick(png());
    expect(screen.getByRole('button', { name: '프로필 수정' })).toBeDisabled();
    pick(png());
    expect(uploadFile).toHaveBeenCalledTimes(1);
    await act(async () => answer(ok(31)));
    expect(putBff).toHaveBeenCalledWith('/api/bff/me/profile/image', { uploadId: 31 }, ME.id);
    expect(document.querySelector('img')).toHaveAttribute('src', '/new.png');
    expect(screen.getByText('사진을 바꿨습니다.')).toBeInTheDocument();
  });

  it('사진을 바꾼 뒤 저장해도 새 사진이 남는다', async () => {
    uploadFile.mockResolvedValue(ok(31));
    putBff.mockResolvedValueOnce(ok({ profileImageUrl: '/new.png' })).mockResolvedValue(ok({ ...PROFILE, bio: '수정됨' }));
    await show();
    pick(png());
    await screen.findByText('사진을 바꿨습니다.');
    fireEvent.click(screen.getByRole('button', { name: '프로필 수정' }));
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await screen.findByRole('button', { name: '프로필 수정' });
    expect(document.querySelector('img')).toHaveAttribute('src', '/new.png');
  });
});
