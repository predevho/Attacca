export type NicknameChangeStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELED';

/** 인증 연주자의 닉네임 변경 신청. 탈퇴가 확정된 회원의 신청은 이름과 사유가 지워져 null이다. */
export type NicknameChange = {
  id: number;
  memberId: number;
  previousNickname: string | null;
  requestedNickname: string | null;
  status: NicknameChangeStatus;
  decisionReason: string | null;
  decidedAt: string | null;
  createdAt: string;
};
