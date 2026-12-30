import { describe, it, expect, vi, beforeEach } from 'vitest';
import { mockUploads, uploadFile } from './helpers/uploadMock';

const { postBff, putBff } = vi.hoisted(() => ({
  putBff: vi.fn(),
  postBff: vi.fn(),
}));

vi.mock('@/lib/api', () => ({
  putBff,
  postBff,
  deleteBff: vi.fn(),
}));
vi.mock('@/lib/uploads/uploadFile', (original) => mockUploads(original));

import {
  saveProfile,
  changeProfileImage,
  changePassword,
  requestWithdrawal,
  sendWithdrawalCode,
} from '@/features/profile/api/profileApi';

describe('profileApi', () => {
  beforeEach(() => vi.clearAllMocks());

  it('프로필 저장은 악기와 소개만 보낸다', async () => {
    await saveProfile({ instruments: ['VIOLIN'], bio: '소개' });

    expect(putBff).toHaveBeenCalledWith('/api/bff/me/profile', {
      instruments: ['VIOLIN'],
      bio: '소개',
    });
  });

  it('사진은 저장소에 올린 뒤 그 번호를 프로필에 붙이고, 올리지 못하면 붙이지 않는다', async () => {
    const photo = new File(['x'], 'a.png', { type: 'image/png' });
    uploadFile.mockResolvedValueOnce({ ok: false, status: 409, message: '실패' });
    expect(await changeProfileImage(7, photo)).toEqual({ ok: false, status: 409, message: '실패' });
    expect(putBff).not.toHaveBeenCalled();

    uploadFile.mockResolvedValueOnce({ ok: true, data: 31, message: null });
    await changeProfileImage(7, photo);
    expect(uploadFile).toHaveBeenLastCalledWith(photo, 7);
    expect(putBff).toHaveBeenCalledWith('/api/bff/me/profile/image', { uploadId: 31 }, 7);
  });

  it('비밀번호 변경 요청에는 확인란을 포함하지 않는다', async () => {
    await changePassword({ currentPassword: 'old', newPassword: 'new-password' });

    expect(putBff).toHaveBeenCalledWith('/api/bff/members/me/password', {
      currentPassword: 'old',
      newPassword: 'new-password',
    });
  });

  it('탈퇴 신청에는 화면을 연 회원의 번호를 함께 보낸다', async () => {
    await requestWithdrawal(7, { password: 'pw' });
    await sendWithdrawalCode(7);

    expect(postBff.mock.calls).toEqual([
      ['/api/bff/members/me/withdrawal', { password: 'pw' }, 7],
      ['/api/bff/members/me/withdrawal/code', undefined, 7],
    ]);
  });
});
