import { useSyncExternalStore } from 'react';
import { getBff, peekBff } from '@/lib/api';

type Unread = { account: number; count: number; /** 몇 번째로 확인한 결과인지. 수가 같아도 확인할 때마다 오른다. */ checks: number };

/**
 * 읽지 않은 알림 수. 헤더의 종과 알림 화면이 함께 본다.
 * 누구의 수인지 함께 두어, 계정을 바꾼 뒤 앞 회원의 수가 보이지 않게 한다.
 */
let current: Unread | null = null;
let latest = 0;
const listeners = new Set<() => void>();

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => { listeners.delete(listener); };
}

/**
 * 수를 다시 읽는다. 읽지 못하면 알던 수를 그대로 둔다. 겹쳐 보냈으면 마지막에 보낸 것만 쓴다.
 * `quiet`는 사용자가 움직이지 않아도 되풀이하는 확인이다. 로그인 기한을 늘리지 않는다.
 * 로그인이 끝났거나 계정이 바뀌었으면 false를 준다.
 */
export async function refreshUnread(account: number, quiet = false): Promise<boolean> {
  const mine = ++latest;
  const r = await (quiet ? peekBff : getBff)<{ count: number }>('/api/bff/notifications/unread-count', account);
  if (mine !== latest || r === null) return true;
  if (r.status === 401 || r.status === 409) return false;
  if (!r.ok || typeof r.data?.count !== 'number') return true;
  current = { account, count: r.data.count, checks: (current?.checks ?? 0) + 1 };
  listeners.forEach((listener) => listener());
  return true;
}

/** 아직 모르면 null. */
export function useUnread(account: number): Unread | null {
  return useSyncExternalStore(subscribe, () => (current?.account === account ? current : null), () => null);
}
