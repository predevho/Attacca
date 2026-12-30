import type { PayType, Posting, RegionOption } from '@/lib/recruitment/types';

export const PAY_TYPES: { value: PayType; label: string }[] = [
  { value: 'PAID', label: '유급' },
  { value: 'UNPAID', label: '무급' },
  { value: 'NEGOTIABLE', label: '협의' },
];

/** 보수. 구분을 고르게 하기 전의 공고는 적어 둔 글만 보여준다. */
export function payText({ payType, fee }: Pick<Posting, 'payType' | 'fee'>): string {
  if (payType === null) return fee ?? '보수 미기재';
  const label = { PAID: '유급', UNPAID: '무급', NEGOTIABLE: '보수 협의' }[payType];
  return fee ? `${label} · ${fee}` : label;
}

/** 지역. 지역을 고르게 하기 전의 공고는 글로 적은 위치만 있다. 둘 다 없으면 null. */
export function regionText({ region, location }: Pick<Posting, 'region' | 'location'>): string | null {
  return region?.name ?? location;
}

/** 이 코드를 담고 있는 첫 단계 지역(시·도, 온라인, 전국). 모르는 코드면 undefined. */
export function topRegionOf(code: string, regions: RegionOption[]): RegionOption | undefined {
  return regions.find((r) => r.code === code || r.children.some((c) => c.code === code));
}
