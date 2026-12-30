import { kstTime } from '@/lib/time/kst';
import type { Application, ApplyFormValues, GrantFormValues, OwnershipCode, VerificationStatus } from '@/lib/verification/types';
import { isHttpUrl } from '@/lib/url';

/** 지금 쓸 수 있는 계정 확인 코드. 기한이 지났으면 null이다. */
export function usableCode({ ownershipCode }: Pick<Application, 'ownershipCode'>, now: Date): OwnershipCode | null {
  return ownershipCode && kstTime(ownershipCode.expiresAt) > now.getTime() ? ownershipCode : null;
}

// 증빙 링크 가드는 공용(lib/url.ts)으로 올렸다. 기존 호출부를 위해 여기서 다시 내보낸다.
export { isHttpUrl };

const MAX_URL_LENGTH = 500;

/** `index`는 잘못된 링크의 순서. */
export type ApplyError = { field: keyof ApplyFormValues; index?: number; message: string };

/** 신청 폼 검증. 첫 에러 또는 null. BE ApplyRequest 규칙과 일치(빈 링크는 개수에서 제외). */
export function validateApply(v: ApplyFormValues): ApplyError | null {
  if (!v.statement.trim()) return { field: 'statement', message: '지원 사유를 입력해 주세요.' };
  if (v.statement.length > 1000) return { field: 'statement', message: '지원 사유는 1000자를 넘을 수 없습니다.' };
  const nonEmpty = v.evidenceUrls.filter((u) => u.trim() !== '');
  if (nonEmpty.length > 10) return { field: 'evidenceUrls', message: '활동 링크는 10개까지 적을 수 있습니다.' };
  const long = v.evidenceUrls.findIndex((u) => u.trim().length > MAX_URL_LENGTH);
  if (long >= 0) return { field: 'evidenceUrls', index: long, message: `주소는 ${MAX_URL_LENGTH}자까지 적을 수 있습니다.` };
  const index = v.evidenceUrls.findIndex((u) => u.trim() !== '' && (!isHttpUrl(u) || /\s/.test(u.trim())));
  if (index >= 0) return { field: 'evidenceUrls', index, message: 'http:// 또는 https:// 로 시작하는 주소를 적어 주세요.' };
  if (!v.agreedPublicProfile) return { field: 'agreedPublicProfile', message: '프로필 공개에 동의해야 신청할 수 있습니다.' };
  return null;
}

/** 거절/철회 사유 검증(필수·≤500). */
export function validateReason(reason: string): string | null {
  if (!reason.trim()) return '처리 사유를 입력해 주세요.';
  if (reason.length > 500) return '처리 사유는 500자를 넘을 수 없습니다.';
  return null;
}

export type GrantError = { field: keyof GrantFormValues; message: string };

/** 직접지정 폼 검증. 첫 에러 또는 null. */
export function validateGrant(v: GrantFormValues): GrantError | null {
  // 숫자만 받는다. Number는 1e2나 0x10도 읽어 다른 회원을 지정하게 된다.
  if (!/^[1-9]\d*$/.test(v.memberId.trim()) || !Number.isSafeInteger(Number(v.memberId))) return { field: 'memberId', message: '회원 번호를 숫자로 적어 주세요.' };
  if (!v.checkedEvidence.trim()) return { field: 'checkedEvidence', message: '무엇을 확인했는지 적어 주세요.' };
  return null;
}

export function statusLabel(status: VerificationStatus): string {
  switch (status) {
    case 'PENDING': return '심사 중';
    case 'APPROVED': return '승인됨';
    case 'REJECTED': return '거절됨';
    case 'REVOKED': return '철회됨';
  }
}

/** 재신청 가능 여부. 활성 신청(PENDING/APPROVED)은 불가, 종료 상태만 가능. */
export function canReapply(status: VerificationStatus): boolean {
  return status === 'REJECTED' || status === 'REVOKED';
}

/** 폼 값 → 신청 요청. 빈/공백 링크 제거 + trim. */
export function toApplyRequest(v: ApplyFormValues) {
  return { statement: v.statement, evidenceUrls: v.evidenceUrls.map((u) => u.trim()).filter((u) => u !== ''), agreedPublicProfile: v.agreedPublicProfile };
}

/** 폼 값 → 직접지정 요청. memberId 숫자화, 빈 reason은 null(공백 trim). */
export function toGrantRequest(v: GrantFormValues) {
  const reason = v.reason.trim();
  return { memberId: Number(v.memberId), checkedEvidence: v.checkedEvidence.trim(), reason: reason === '' ? null : reason };
}
