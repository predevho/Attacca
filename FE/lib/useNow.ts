'use client';

import { useEffect, useState } from 'react';

/**
 * 지금 시각. 매 분 0초에, 그리고 다른 탭에 있다가 돌아왔을 때 새로 읽는다.
 * "오늘 마감" 같은 표시가 화면을 켜 둔 사이 틀린 말이 되지 않게 한다.
 */
export function useNow(): Date {
  const [now, setNow] = useState(() => new Date());

  useEffect(() => {
    const update = () => { if (document.visibilityState === 'visible') setNow(new Date()); };
    // 마감과 자정은 분 단위이므로 매 분이 바뀌는 순간에 맞춘다. 들어온 때부터 60초씩 세면 최대 1분 늦는다.
    let timer: ReturnType<typeof setTimeout>;
    const schedule = () => { timer = setTimeout(() => { update(); schedule(); }, 60_000 - (Date.now() % 60_000)); };
    schedule();
    document.addEventListener('visibilitychange', update);
    return () => {
      clearTimeout(timer);
      document.removeEventListener('visibilitychange', update);
    };
  }, []);

  return now;
}
