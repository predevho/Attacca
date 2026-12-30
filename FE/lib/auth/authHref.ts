import { safeNext } from '@/lib/home/logic';

/** 로그인·가입 화면 주소. 원래 가려던 곳(next)을 잃지 않게 붙인다. 사이트 밖 주소는 버린다. */
export function authHref(path: string, next: string | null | undefined, params: Record<string, string> = {}): string {
  const query = new URLSearchParams(params);
  const target = safeNext(next);
  if (target !== '/') query.set('next', target);
  return query.size ? `${path}?${query}` : path;
}
