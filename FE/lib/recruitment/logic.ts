import { toInputTime } from '@/lib/time/kst';
import type { ApplicationStatus, Posting, PostingFormValues, PostingState } from '@/lib/recruitment/types';

/** 클라이언트 폼 검증. 첫 에러 메시지 또는 null. BE RecruitmentPostingRequest 규칙과 일치. */
/** `instrument`는 그 파트의 인원 칸이 잘못됐을 때만 있다. */
export type PostingError = { field: keyof PostingFormValues; instrument?: string; message: string };

const MAX_HEADCOUNT = 999;

function isHeadcount(value: string): boolean {
  const count = value.trim();
  return count === '' || (/^\d+$/.test(count) && Number(count) >= 1 && Number(count) <= MAX_HEADCOUNT);
}

export function validatePosting(v: PostingFormValues): PostingError | null {
  if (!v.title.trim()) return { field: 'title', message: '제목을 입력해 주세요.' };
  if (v.title.length > 100) return { field: 'title', message: '제목은 100자를 넘을 수 없습니다.' };
  if (v.parts.length === 0) return { field: 'parts', message: '모집 파트를 하나 이상 선택해 주세요.' };
  const wrong = v.parts.find((p) => !isHeadcount(p.headcount));
  if (wrong) {
    return { field: 'parts', instrument: wrong.instrument, message: `모집 인원은 1~${MAX_HEADCOUNT} 사이의 숫자로 입력해 주세요.` };
  }
  if (v.region === '') return { field: 'region', message: '활동 지역을 골라 주세요.' };
  if (v.location.length > 200) return { field: 'location', message: '자세한 위치는 200자를 넘을 수 없습니다.' };
  if (v.payType === '') return { field: 'payType', message: '보수를 골라 주세요.' };
  if (v.fee.length > 200) return { field: 'fee', message: '금액과 조건은 200자를 넘을 수 없습니다.' };
  if (v.description.length > 2000) return { field: 'description', message: '설명은 2000자를 넘을 수 없습니다.' };
  return null;
}

/** 폼 값 → BE 요청 본문. 빈 문자열은 null, 인원은 숫자 또는 null, deadline 빈 값은 null(상시모집). */
export function toPostingRequest(v: PostingFormValues, attachmentIds: number[] = []) {
  return {
    title: v.title,
    description: v.description.trim() === '' ? null : v.description,
    parts: v.parts.map((p) => ({ instrument: p.instrument, headcount: p.headcount.trim() === '' ? null : Number(p.headcount) })),
    region: v.region,
    location: v.location.trim() === '' ? null : v.location,
    payType: v.payType,
    fee: v.fee.trim() === '' ? null : v.fee,
    deadline: v.deadline === '' ? null : v.deadline,
    attachmentIds,
  };
}

/** Posting → 폼 값(수정 페이지 초기값). null은 빈 문자열, deadline은 datetime-local용 16자. */
export function toFormValues(p: Posting): PostingFormValues {
  return {
    title: p.title,
    description: p.description ?? '',
    parts: p.parts.map((part) => ({ instrument: part.instrument, headcount: part.headcount === null ? '' : String(part.headcount) })),
    region: p.region?.code ?? '',
    location: p.location ?? '',
    payType: p.payType ?? '',
    fee: p.fee ?? '',
    deadline: p.deadline ? toInputTime(p.deadline) : '',
  };
}

/** 답을 줄 사람이 없는 대기 중 지원은 기다리게 두지 않는다. */
export function isUnanswerable({ status, postingState }: { status: ApplicationStatus; postingState: PostingState }): boolean {
  return status === 'PENDING' && (postingState === 'ABANDONED' || postingState === 'DELETED');
}

export function applicationStatusLabel(status: ApplicationStatus): string {
  switch (status) {
    case 'PENDING': return '대기 중';
    case 'ACCEPTED': return '수락됨';
    case 'REJECTED': return '거절됨';
    case 'WITHDRAWN': return '철회됨';
    case 'CANCELED': return '취소됨';
  }
}
