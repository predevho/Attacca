import { PAY_TYPES } from '@/lib/recruitment/conditions';
import type { PayType, RecruitmentScope } from '@/lib/recruitment/types';

/** 구인 목록이 보여주는 조건. 주소에 담아 뒤로 가기와 공유가 되게 한다. 거르지 않는 조건은 ''. */
export type ListQuery = { scope: RecruitmentScope; part: string; region: string; pay: PayType | '' };

const SCOPES = new Map<string, RecruitmentScope>([['open', 'OPEN'], ['closed', 'CLOSED'], ['all', 'ALL']]);

/** 주소의 값은 누구나 바꿀 수 있으므로, 모르는 상태와 코드 모양이 아닌 값은 버린다. */
export function parseListQuery(params: Pick<URLSearchParams, 'get'>): ListQuery {
  const part = params.get('part') ?? '';
  const region = params.get('region') ?? '';
  const pay = params.get('pay')?.toUpperCase();
  return {
    scope: SCOPES.get(params.get('scope') ?? '') ?? 'OPEN',
    part: /^[A-Z_]{1,40}$/.test(part) ? part : '',
    region: /^[A-Z0-9]{1,10}$/.test(region) ? region : '',
    pay: PAY_TYPES.find((p) => p.value === pay)?.value ?? '',
  };
}

export function listHref({ scope, part, region, pay }: ListQuery): string {
  const params = new URLSearchParams();
  if (scope !== 'OPEN') params.set('scope', scope.toLowerCase());
  if (part) params.set('part', part);
  if (region) params.set('region', region);
  if (pay) params.set('pay', pay.toLowerCase());
  const query = params.toString();
  return query ? `/recruitments?${query}` : '/recruitments';
}

/** 서버에 보낼 조건. */
export function searchParams({ scope, part, region, pay }: ListQuery, cursor: string | null): string {
  const params = new URLSearchParams({ scope });
  if (part) params.set('instrument', part);
  if (region) params.set('region', region);
  if (pay) params.set('payType', pay);
  if (cursor) params.set('cursor', cursor);
  return params.toString();
}
