'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { getBff } from '@/lib/api';
import { unreadText } from '@/lib/chat/room';

const REFRESH_EVERY = 20_000;

/** 받은 메시지 요청이 있을 때만 대화 목록 위에 보인다. 읽지 못하면 마지막으로 안 수를 그대로 둔다. */
export function RequestsLink({ account }: { account: number }) {
  const [count, setCount] = useState(0);

  useEffect(() => {
    let left = false;
    let reads = 0;
    const refresh = () => {
      if (document.visibilityState !== 'visible') return;
      const read = ++reads; // 먼저 보낸 요청의 늦은 답은 버린다
      void getBff<{ count: number }>('/api/bff/chat/requests/count', account).then((r) => {
        if (!left && read === reads && r.ok && r.data) setCount(r.data.count);
      });
    };
    refresh();
    const timer = setInterval(refresh, REFRESH_EVERY);
    document.addEventListener('visibilitychange', refresh);
    return () => { left = true; clearInterval(timer); document.removeEventListener('visibilitychange', refresh); };
  }, [account]);

  if (count === 0) return null;
  return (
    <Link href="/chat/requests" className="mb-2 flex min-h-12 items-center gap-2 rounded-lg bg-surface-muted px-3 text-sm font-medium">
      메시지 요청
      <span className="ml-auto text-brand">{unreadText(count)}<span className="sr-only">개</span></span>
      <span aria-hidden="true" className="text-ink-muted">›</span>
    </Link>
  );
}
