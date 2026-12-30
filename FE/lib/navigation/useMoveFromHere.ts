'use client';

import { useCallback, useEffect, useRef } from 'react';
import { useRouter } from 'next/navigation';
import { loadPage } from '@/lib/navigation/loadPage';

/**
 * 요청이 끝난 뒤 다른 화면으로 보낼 때 쓴다. 기다리는 사이 사용자가 이미 다른 화면으로 갔으면 이동하지 않는다.
 * 그냥 router.push를 쓰면 늦게 온 응답이 새 화면을 보던 사용자를 끌고 간다.
 * 지운 글처럼 뒤로 가기로 다시 볼 수 없는 화면을 떠날 때는 'replace'를 쓴다.
 *
 * 막 로그인했으면 'enter'를 쓴다. Next는 화면에 보인 링크를 미리 받아 두는데, 로그인하기 전에 받은 것은
 * 로그인 화면으로 보내는 응답이다. 그대로 이동하면 그 응답이 쓰여 로그인 화면으로 되돌아온다.
 */
export function useMoveFromHere(): (href: string, how?: 'push' | 'replace' | 'enter') => void {
  const router = useRouter();
  const routerRef = useRef(router);
  const hereRef = useRef(false);

  useEffect(() => { routerRef.current = router; }, [router]);
  useEffect(() => {
    hereRef.current = true;
    return () => { hereRef.current = false; };
  }, []);

  return useCallback((href, how = 'push') => {
    if (!hereRef.current) return;
    if (how === 'enter') loadPage(href);
    else routerRef.current[how](href);
  }, []);
}
