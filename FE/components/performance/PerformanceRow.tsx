'use client';

import { useState } from 'react';
import Link from 'next/link';
import { AuthorBadge } from '@/components/feed/AuthorBadge';
import { countdown } from '@/lib/performance/schedule';
import type { Performance } from '@/lib/performance/types';
import { kstParts } from '@/lib/time/kst';

type PerformanceRowProps = {
  performance: Performance;
  now: Date;
  /** 가장 가까운 공연. 포스터가 있고 화면이 360px 이상이면 크게 보여준다. */
  lead?: boolean;
  onOpen?: (performanceId: number) => void;
};

/** 공연 목록의 한 줄. 날짜를 먼저 읽고 제목과 장소를 읽는다. */
export function PerformanceRow({ performance, now, lead = false, onOpen }: PerformanceRowProps) {
  const [posterFailed, setPosterFailed] = useState(false);
  const { month, day, weekday, time } = kstParts(performance.performedAt);
  const remaining = countdown(performance.performedAt, now);
  const poster = posterFailed ? null : performance.posterImageUrl;
  const big = lead && poster !== null;

  // 큰 모양도 같은 요소를 옮겨 놓기만 한다. 두 벌을 그리면 화면 낭독기가 두 번 읽는다.
  const layout = !poster ? 'grid-cols-[2.75rem_1fr]'
    : big ? 'grid-cols-[2.75rem_1fr_3.625rem] min-[360px]:grid-cols-[min(40%,148px)_1fr] min-[360px]:grid-rows-[auto_1fr] min-[360px]:gap-y-2'
      : 'grid-cols-[2.75rem_1fr_3.625rem]';

  return (
    <li data-item-id={performance.id} className={`relative grid items-start gap-x-4 border-t border-line py-4 hover:bg-surface-muted/50 ${layout}`}>
      {/* 요일은 줄이지 않는다. 숫자 옆의 "월"은 달로 읽힌다. */}
      <time
        dateTime={performance.performedAt}
        className={`text-center leading-tight ${big ? 'min-[360px]:col-start-2 min-[360px]:row-start-1 min-[360px]:text-left' : ''}`}
      >
        <span className="sr-only">{month}월 </span>
        <span className={`font-title text-[27px] font-semibold tabular-nums ${big ? 'min-[360px]:text-[52px] min-[360px]:leading-none' : ''}`}>{day}</span>
        <span className="sr-only">일 </span>
        <span className={`block whitespace-nowrap text-xs text-ink-muted ${big ? 'min-[360px]:ml-2 min-[360px]:inline min-[360px]:text-sm' : ''}`}>{weekday}요일</span>
      </time>

      <div className={`min-w-0 ${big ? 'min-[360px]:col-start-2 min-[360px]:row-start-2' : ''}`}>
        <p className="text-sm tabular-nums text-ink-muted">
          {time}{remaining && <> · <span className={remaining === '오늘' ? 'font-semibold text-danger' : 'font-semibold text-brand'}>{remaining}</span></>}
        </p>
        <h3 className={`mt-1 font-title font-semibold leading-snug ${big ? 'text-[17px] min-[360px]:text-xl' : 'text-[17px]'}`}>
          <Link href={`/performances/${performance.id}`} onNavigate={() => onOpen?.(performance.id)} className="after:absolute after:inset-0">{performance.title}</Link>
        </h3>
        <p className="mt-1 text-sm">{performance.venue}</p>
        {big && performance.ticketInfo && <p className="mt-1 hidden text-sm text-ink-muted min-[360px]:block">{performance.ticketInfo}</p>}
        <p className="mt-1 text-[13px] text-ink-faint"><AuthorBadge author={performance.organizer} /></p>
      </div>

      {poster && (
        // 제목이 바로 옆에 있어 화면 낭독기에는 장식이다. 비율을 고정해 늦게 떠도 줄이 밀리지 않게 한다.
        <img
          src={poster}
          alt=""
          onError={() => setPosterFailed(true)}
          className={`aspect-[5/7] w-full rounded bg-surface-muted object-cover ${big ? 'min-[360px]:col-start-1 min-[360px]:row-span-2 min-[360px]:row-start-1' : ''}`}
        />
      )}
    </li>
  );
}
