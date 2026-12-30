import type { Application, PostingPart, RegionOption } from '@/lib/recruitment/types';

/** 모집 파트 하나. 인원을 주면 확정 수에 따라 full이 정해진다. */
export function part(instrument: string, headcount: number | null = null, accepted = 0, applied = accepted): PostingPart {
  return { instrument, headcount, accepted, applied, full: headcount !== null && accepted >= headcount };
}

export function applicationOf(over: Partial<Application> = {}): Application {
  return {
    id: 1, postingId: 7, postingTitle: '첼로 구함', postingState: 'VISIBLE', applicant: { id: 2, nickname: '지원자1', verified: false },
    instrument: 'PIANO', message: '잘 부탁드립니다', status: 'PENDING', cancellation: null, createdAt: '', updatedAt: '', ...over,
  };
}

export const REGIONS: RegionOption[] = [
  { code: 'ONLINE', name: '온라인', children: [] },
  { code: '11', name: '서울특별시', children: [{ code: '11110', name: '종로구', children: [] }, { code: '11650', name: '서초구', children: [] }] },
  { code: '26', name: '부산광역시', children: [{ code: '26110', name: '중구', children: [] }] },
];
export const SEOCHO = { code: '11650', name: '서울특별시 서초구' };
/** 폼에서 꼭 골라야 하는 지역과 보수. */
export const REQUIRED = { region: SEOCHO.code, payType: 'PAID' as const };
