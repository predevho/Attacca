import { toInputTime } from '@/lib/time/kst';
import { isHttpUrl } from '@/lib/url';
import type { Performance, PerformanceFormValues } from '@/lib/performance/types';

export type PerformanceError = { field: keyof PerformanceFormValues; message: string };

/** 클라이언트 측 폼 검증. 화면에서 위에 있는 칸부터 첫 오류 하나를 돌려준다. */
export function validatePerformance(v: PerformanceFormValues): PerformanceError | null {
  if (!v.title.trim()) return { field: 'title', message: '공연명을 입력해 주세요.' };
  if (v.title.length > 100) return { field: 'title', message: '공연명은 100자를 넘을 수 없습니다.' };
  if (!v.performedAt) return { field: 'performedAt', message: '공연 일시를 입력해 주세요.' };
  if (!v.venue.trim()) return { field: 'venue', message: '장소를 입력해 주세요.' };
  if (v.venue.length > 200) return { field: 'venue', message: '장소는 200자를 넘을 수 없습니다.' };
  if (v.ticketInfo.length > 200) return { field: 'ticketInfo', message: '관람료 안내는 200자를 넘을 수 없습니다.' };
  if (v.ticketUrl.length > 500) return { field: 'ticketUrl', message: '링크는 500자를 넘을 수 없습니다.' };
  if (v.ticketUrl.trim() && !isHttpUrl(v.ticketUrl.trim())) {
    return { field: 'ticketUrl', message: 'http:// 또는 https://로 시작하는 주소를 적어 주세요.' };
  }
  if (v.program.length > 2000) return { field: 'program', message: '프로그램은 2000자를 넘을 수 없습니다.' };
  if (v.description.length > 2000) return { field: 'description', message: '소개는 2000자를 넘을 수 없습니다.' };
  return null;
}

/** Performance → 수정 폼 초기값. */
export function toFormValues(p: Performance): PerformanceFormValues {
  return {
    title: p.title, performedAt: toInputTime(p.performedAt), venue: p.venue,
    ticketInfo: p.ticketInfo ?? '', ticketUrl: p.ticketUrl ?? '', program: p.program ?? '', description: p.description ?? '',
  };
}
