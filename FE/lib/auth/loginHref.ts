import { authHref } from '@/lib/auth/authHref';

/** 로그인이 끝났을 때(401) 갈 주소. 로그인하면 지금 화면으로 돌아온다. */
export function loginHref(): string {
  return authHref('/login', window.location.pathname + window.location.search);
}
