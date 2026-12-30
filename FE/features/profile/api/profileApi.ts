import { deleteBff, getBff, patchBff, postBff, putBff, type BffResult } from '@/lib/api';
import type { Profile } from '@/features/profile/model/profile';
import { uploadFile } from '@/lib/uploads/uploadFile';
import type { NicknameChange } from '@/lib/verification/nicknameChange';

export function saveProfile(profile: Pick<Profile, 'instruments'> & { bio: string }): Promise<BffResult<Profile>> {
  return putBff<Profile>('/api/bff/me/profile', profile);
}

/** 사진을 올리고 내 프로필에 붙인다. */
export async function changeProfileImage(memberId: number, file: File): Promise<BffResult<{ profileImageUrl: string }>> {
  const uploaded = await uploadFile(file, memberId);
  if (!uploaded.ok) return { ok: false, status: uploaded.status, message: uploaded.message };
  return putBff<{ profileImageUrl: string }>('/api/bff/me/profile/image', { uploadId: uploaded.data }, memberId);
}

const NICKNAME_CHANGE = '/api/bff/members/me/nickname-change';

/** 일반 회원이 닉네임을 바로 바꾼다. 화면을 연 회원의 번호를 함께 보내 다른 계정의 이름이 바뀌지 않게 한다. */
export function changeNickname(memberId: number, nickname: string): Promise<BffResult> {
  return patchBff('/api/bff/members/me', { nickname }, memberId);
}

/** 인증 연주자의 최근 변경 신청. 신청한 적이 없으면 data가 null이다. */
export function readNicknameChange(memberId: number): Promise<BffResult<NicknameChange | null>> {
  return getBff<NicknameChange | null>(NICKNAME_CHANGE, memberId);
}

export function requestNicknameChange(memberId: number, nickname: string): Promise<BffResult<NicknameChange>> {
  return postBff<NicknameChange>(NICKNAME_CHANGE, { nickname }, memberId);
}

export function cancelNicknameChange(memberId: number, id: number): Promise<BffResult> {
  return deleteBff(`${NICKNAME_CHANGE}/${id}`, memberId);
}

export function changePassword(body: { currentPassword: string; newPassword: string }): Promise<BffResult> {
  return putBff('/api/bff/members/me/password', body);
}

export function logoutDevice(id: string): Promise<BffResult> {
  return deleteBff(`/api/bff/me/sessions/${encodeURIComponent(id)}`);
}

export function logoutAllDevices(): Promise<BffResult> {
  return deleteBff('/api/bff/me/sessions');
}

/** 화면을 연 회원의 번호를 함께 보내, 그 사이 다른 탭에서 바꾼 계정이 탈퇴되지 않게 한다. */
export function requestWithdrawal(memberId: number, proof: { password: string } | { code: string }): Promise<BffResult> {
  return postBff('/api/bff/members/me/withdrawal', proof, memberId);
}

export function sendWithdrawalCode(memberId: number): Promise<BffResult> {
  return postBff('/api/bff/members/me/withdrawal/code', undefined, memberId);
}
