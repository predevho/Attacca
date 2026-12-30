import type { InstrumentOption, PostingPart } from '@/lib/recruitment/types';

/**
 * 악기 enum명 → 표시 이름. 옵션은 `/api/bff/profile-options`에서 온다.
 *
 * 모르는 코드는 **코드 그대로** 남긴다. BE에 악기가 추가됐거나 옵션 요청이 실패했을 때
 * 빈칸이 되면 "파트를 안 적은 공고"처럼 보이는데, 그게 코드가 보이는 것보다 나쁘다.
 */
export function labelOf(code: string, options: InstrumentOption[]): string {
  return options.find((o) => o.code === code)?.label ?? code;
}

/**
 * 파트를 늘 같은 순서(악기 목록 순)로 세운다.
 * 목록에서 고른 파트는 맨 앞에 두고, 모르는 코드는 맨 뒤에 남긴다.
 */
export function sortParts<T extends { instrument: string }>(parts: T[], options: InstrumentOption[], selected = ''): T[] {
  const order = new Map(options.map((o, i) => [o.code, i]));
  const rank = (code: string) => (code === selected ? -1 : order.get(code) ?? options.length);
  return [...parts].sort((a, b) => rank(a.instrument) - rank(b.instrument) || a.instrument.localeCompare(b.instrument));
}

/** 목록 한 줄에 쓰는 파트와 인원. 예: "바이올린 2명, 첼로 1명". 인원을 정하지 않은 파트는 이름만 쓴다. */
export function partSummary(parts: PostingPart[], options: InstrumentOption[], selected = ''): string {
  const texts = sortParts(parts, options, selected)
    .map((p) => labelOf(p.instrument, options) + (p.headcount === null ? '' : ` ${p.headcount}명`));
  // 셋까지는 모두 쓴다. "외 1개"로 줄여도 짧아지지 않기 때문이다.
  return texts.length <= 3 ? texts.join(', ') : `${texts.slice(0, 2).join(', ')} 외 ${texts.length - 2}개`;
}

/** 파트 하나가 얼마나 찼는지. 예: "확정 1/2명 · 지원 5명" */
export function partProgress({ headcount, accepted, applied, full }: PostingPart): string {
  if (full) return `모집 완료 · ${accepted}명 확정`;
  const confirmed = headcount === null ? `인원 미정${accepted > 0 ? ` · 확정 ${accepted}명` : ''}` : `확정 ${accepted}/${headcount}명`;
  return `${confirmed} · 지원 ${applied}명`;
}
