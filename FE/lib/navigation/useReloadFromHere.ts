'use client';

import { useCallback, useEffect, useRef } from 'react';
import { reloadPage } from '@/lib/reloadPage';

/**
 * 읽는 사이 다른 계정으로 바뀐 것을 알았을 때 화면을 다시 연다.
 * 기다리는 사이 사용자가 다른 화면으로 갔으면 하지 않는다. 그 화면에서 쓰던 글이 사라진다.
 */
export function useReloadFromHere(): () => void {
  const hereRef = useRef(false);
  useEffect(() => {
    hereRef.current = true;
    return () => { hereRef.current = false; };
  }, []);
  return useCallback(() => { if (hereRef.current) reloadPage(); }, []);
}
