'use client';

import { useEffect } from 'react';
import Link from 'next/link';
import { refreshUnread, useUnread } from '@/lib/notification/unread';

const EVERY_MS = 30_000;

type NotificationBellProps = {
  account: number;
  pathname: string;
  /** 로그인이 끝났거나 다른 계정으로 바뀌었다. */
  onEnded: () => void;
};

/**
 * 헤더의 종. 화면을 옮길 때와 이 탭으로 돌아왔을 때, 그리고 보고 있는 동안 30초마다 읽지 않은 수를 확인한다.
 * 보이지 않는 탭에서는 확인하지 않는다. 30초마다의 확인은 로그인 기한을 늘리지 않는다.
 */
export function NotificationBell({ account, pathname, onEnded }: NotificationBellProps) {
  const count = useUnread(account)?.count ?? 0;

  useEffect(() => { void refreshUnread(account).then((ok) => { if (!ok) onEnded(); }); }, [account, pathname, onEnded]);
  useEffect(() => {
    const check = async (quiet: boolean) => {
      if (document.visibilityState === 'visible' && !(await refreshUnread(account, quiet))) onEnded();
    };
    const timer = setInterval(() => void check(true), EVERY_MS);
    const onReturn = () => void check(false);
    document.addEventListener('visibilitychange', onReturn);
    return () => {
      clearInterval(timer);
      document.removeEventListener('visibilitychange', onReturn);
    };
  }, [account, onEnded]);

  return (
    <Link href="/notifications" aria-current={pathname === '/notifications' ? 'page' : undefined}
      aria-label={count > 0 ? `알림, 읽지 않은 알림 ${count}개` : '알림'}
      className="relative grid size-11 place-items-center rounded-full">
      <svg aria-hidden="true" viewBox="0 0 24 24" className="size-6" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
        <path d="M6 9.5a6 6 0 0 1 12 0c0 5 2 6.5 2 6.5H4s2-1.5 2-6.5Z" />
        <path d="M10 19.5a2.2 2.2 0 0 0 4 0" />
      </svg>
      {count > 0 && (
        <span aria-hidden="true" className="absolute right-0.5 top-1 grid h-[18px] min-w-[18px] place-items-center rounded-full bg-danger px-1 text-[11px] font-bold tabular-nums leading-none text-on-danger">
          {count > 99 ? '99+' : count}
        </span>
      )}
    </Link>
  );
}
