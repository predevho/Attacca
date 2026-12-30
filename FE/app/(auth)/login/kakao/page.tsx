'use client';

import { useEffect, useRef } from 'react';
import { AuthFrame } from '@/components/auth/AuthFrame';
import { StatusMessage } from '@/components/ui/StatusMessage';
import { postBff } from '@/lib/api';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';

/** 카카오에서 돌아온 뒤 로그인을 마치는 동안 잠깐 보이는 화면. */
export default function KakaoLoginPage() {
  const moveTo = useMoveFromHere();
  const startedRef = useRef(false); // 맡겨 둔 code는 한 번만 쓸 수 있다

  useEffect(() => {
    if (startedRef.current) return;
    startedRef.current = true;
    postBff<{ to: string }>('/api/bff/oauth/kakao/complete')
      .then((res) => moveTo(res.data?.to ?? '/login?error=oauth', 'replace'));
  }, [moveTo]);

  return (
    <AuthFrame title="카카오 로그인">
      <StatusMessage tone="info">로그인하고 있습니다…</StatusMessage>
    </AuthFrame>
  );
}
