'use client';

import { useState } from 'react';
import Link from 'next/link';
import { AuthorBadge } from '@/components/feed/AuthorBadge';
import { countdown } from '@/lib/performance/schedule';
import type { Performance } from '@/lib/performance/types';
import { kstParts, kstYear } from '@/lib/time/kst';

/** 홈 맨 위의 공연 한 편. 포스터가 없으면 날짜와 제목이 그 자리를 채운다. */
export function FeaturedPerformance({ performance, now }: { performance: Performance; now: Date }) {
  const [posterFailed, setPosterFailed] = useState(false);
  const poster = posterFailed ? null : performance.posterImageUrl;
  const { year, month, day, weekday, time } = kstParts(performance.performedAt);
  const remaining = countdown(performance.performedAt, now);

  return (
    <article className={`relative grid gap-x-5 border-t border-line py-5 hover:bg-surface-muted/50 sm:gap-x-8 ${poster ? 'min-[360px]:grid-cols-[min(42%,15rem)_1fr]' : ''}`}>
      {poster && (
        // 제목이 바로 옆에 있어 화면 낭독기에는 장식이다. 아주 좁은 화면에서는 글자 자리를 지키려고 뺀다.
        <img src={poster} alt="" onError={() => setPosterFailed(true)}
          className="hidden aspect-[5/7] w-full rounded bg-surface-muted object-cover min-[360px]:block" />
      )}
      <div className="min-w-0 self-center">
        <p>
          <time dateTime={performance.performedAt} className="leading-tight">
            {year !== kstYear(now) && <span className="block text-sm text-ink-muted">{year}년</span>}
            <span className={`block font-title font-semibold tabular-nums ${poster ? 'text-3xl sm:text-5xl' : 'text-5xl sm:text-6xl'}`}>{month}월 {day}일</span>
            <span className="mt-2 block text-sm text-ink-muted">{weekday}요일 {time}</span>
          </time>
        </p>
        {remaining && <p className={`mt-1 text-sm font-semibold ${remaining === '오늘' ? 'text-danger' : 'text-brand'}`}>{remaining}</p>}
        <h3 className="mt-3 break-words font-title text-xl font-semibold leading-snug sm:text-[28px]">
          <Link href={`/performances/${performance.id}`} className="after:absolute after:inset-0">{performance.title}</Link>
        </h3>
        <p className="mt-2">{performance.venue}</p>
        {performance.ticketInfo && <p className="mt-1 text-sm text-ink-muted">{performance.ticketInfo}</p>}
        <p className="mt-1 text-sm text-ink-muted"><AuthorBadge author={performance.organizer} /></p>
      </div>
    </article>
  );
}

/** 포스터가 있는 공연과 같은 크기로 자리를 잡아, 내용이 들어올 때 아래가 밀리지 않게 한다. */
export function FeaturedSkeleton() {
  return (
    <div aria-hidden="true" className="grid gap-x-5 border-t border-line py-5 motion-safe:animate-pulse min-[360px]:grid-cols-[min(42%,15rem)_1fr] sm:gap-x-8">
      <div className="hidden aspect-[5/7] rounded bg-surface-muted min-[360px]:block" />
      <div className="flex min-h-64 flex-col justify-center gap-3">
        <div className="h-9 w-3/5 rounded bg-surface-muted" />
        <div className="h-5 w-full rounded bg-surface-muted" />
        <div className="h-5 w-4/5 rounded bg-surface-muted" />
      </div>
    </div>
  );
}
