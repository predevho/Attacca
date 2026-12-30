'use client';

import { useEffect, useState } from 'react';
import { useRouter } from 'next/navigation';
import { loginHref } from '@/lib/auth/loginHref';
import { getBff } from '@/lib/api';
import type { Me } from '@/lib/feed/types';

/**
 * 로그인이 필요한 화면에서 내 정보를 가져온다.
 *
 * 로그인이 끝났을 때(401)만 로그인 화면으로 보낸다. 서버 오류나 연결 끊김은 로그인이 끝났다는 뜻이 아니므로
 * 이동하지 않고 `failed`로 알린다. 화면은 이때 LoadFailed를 보여준다.
 */
export function useRequireMe(): { me: Me | null; failed: boolean } {
  const router = useRouter();
  const [me, setMe] = useState<Me | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let cancelled = false;
    getBff<Me>('/api/bff/me/identity').then((r) => {
      if (cancelled) return;
      if (r.ok) setMe(r.data as Me);
      else if (r.status === 401) router.push(loginHref());
      else setFailed(true);
    });
    return () => { cancelled = true; };
    // 화면을 열 때 한 번만 확인한다.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return { me, failed };
}
