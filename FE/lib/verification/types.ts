export type VerificationStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'REVOKED';

/** 신청자가 활동 링크의 계정에 올릴 코드. */
export type OwnershipCode = { code: string; expiresAt: string };

export type Application = {
  id: number;
  memberId: number;
  /** 어드민 심사 목록에서만 채워진다. 탈퇴 등으로 표시정보가 없으면 null. */
  applicant: { id: number; nickname: string; verified: boolean } | null;
  /** 관리자가 직접 지정한 인증에는 없다. */
  statement: string | null;
  evidenceUrls: string[];
  status: VerificationStatus;
  decisionReason: string | null;
  decidedBy: number | null;
  decidedAt: string | null;
  createdAt: string;
  /** 승인되면 비회원에게도 프로필을 공개하는 데 동의했는지. 직접 지정되면 false로 시작한다. */
  agreedPublicProfile: boolean;
  /** 심사 중일 때만 있다. */
  ownershipCode?: OwnershipCode | null;
  /** 관리자가 무엇을 확인했는지. 관리자 목록에서만 온다. */
  checkedEvidence?: string | null;
};

/** 신청/재신청 폼 값. */
export type ApplyFormValues = { statement: string; evidenceUrls: string[]; agreedPublicProfile: boolean };

/** 어드민 직접지정 폼 값(입력은 문자열, 전송 시 변환). */
export type GrantFormValues = { memberId: string; checkedEvidence: string; reason: string };
