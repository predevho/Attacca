'use client';

import { useCallback, useEffect, useState } from 'react';
import { getBff } from '@/lib/api';

export type Load<T> = {
  data: T | null;
  status: 'idle' | 'loading' | 'ready' | 'failed';
  /** 실패했을 때의 HTTP 상태 코드. 서버에 닿지 못했으면 없다. */
  code?: number;
  retry: () => void;
};

/**
 * 주소 하나를 읽는다. 주소가 바뀌면 앞의 응답은 버리고, null이면 읽지 않는다.
 * 정상인데 비어 있는 것은 ready이고, 읽지 못한 것만 failed다.
 * `version`이 바뀌면 같은 주소를 다시 읽는다. `account`를 주면 지금 로그인한 회원이 그 회원일 때만 읽는다.
 */
export function useLoad<T>(path: string | null, version = '', account?: number): Load<T> {
  const [attempt, setAttempt] = useState(0);
  // 어느 요청의 결과인지 함께 둔다. 지금 요청의 결과가 아니면 아직 읽는 중이다.
  const request = `${attempt}|${version}|${path}`;
  const [result, setResult] = useState<{ request: string; data: T | null; code?: number } | null>(null);

  useEffect(() => {
    if (path === null) return;
    let left = false;
    void (account === undefined ? getBff<T>(path) : getBff<T>(path, account)).then((r) => {
      if (!left) setResult({ request, data: r.ok ? r.data ?? null : null, code: r.status });
    });
    // 결과를 비워 두지 않으면 다른 주소에 갔다가 돌아왔을 때 옛 결과가 새 결과처럼 보인다.
    return () => { left = true; setResult(null); };
  }, [path, request, account]);

  const retry = useCallback(() => setAttempt((n) => n + 1), []);

  if (path === null) return { data: null, status: 'idle', retry };
  if (result?.request !== request) return { data: null, status: 'loading', retry };
  return { data: result.data, status: result.data === null ? 'failed' : 'ready', code: result.code, retry };
}
