'use client';

import { FeaturedPerformance, FeaturedSkeleton } from '@/components/home/FeaturedPerformance';
import { HomeSection } from '@/components/home/HomeSection';
import { PerformanceRow } from '@/components/performance/PerformanceRow';
import { EmptyState } from '@/components/ui/EmptyState';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { SectionFailed } from '@/components/ui/SectionFailed';
import type { CursorPage } from '@/lib/feed/types';
import type { PublicPerformance } from '@/lib/home/types';
import { groupByMonth } from '@/lib/performance/schedule';
import type { Performance } from '@/lib/performance/types';
import { useLoad, type Load } from '@/lib/useLoad';

function toPerformance(p: PublicPerformance): Performance {
  return { ...p, organizer: p.organizer ?? { nickname: '알 수 없음', verified: false } };
}

const CALENDAR_LINK = <a href="#schedule" className="inline-flex min-h-11 items-center text-sm text-ink-muted lg:hidden">월간 일정</a>;

/** 다가오는 공연. 하나도 없는 것이 확인됐을 때만 지난 공연 한 편을, 지난 공연이라고 밝히고 보인다. */
export function HomePerformances({ upcoming, now }: { upcoming: Load<CursorPage<PublicPerformance, string>>; now: Date }) {
  const noneUpcoming = upcoming.data?.items.length === 0;
  const past = useLoad<CursorPage<PublicPerformance, string>>(noneUpcoming ? '/api/bff/public/performances?scope=PAST&size=1' : null);
  const shown = noneUpcoming ? past : upcoming;
  const performances = shown.data?.items.map(toPerformance) ?? [];
  const isPast = noneUpcoming && performances.length > 0;
  const [first, ...rest] = performances;

  return (
    <HomeSection id="performances-heading" title={isPast ? '지난 공연' : '다가오는 공연'} extra={CALENDAR_LINK}
      more={{ href: isPast ? '/performances?scope=past' : '/performances', label: '전체 보기' }}>
      {isPast && <p className="pb-3 text-sm text-ink-muted">아직 예정된 공연이 없어 최근에 열린 공연을 보여 드립니다.</p>}
      {shown.status === 'loading' && <><FeaturedSkeleton /><ListSkeleton rows={3} /></>}
      {shown.status === 'failed' && <SectionFailed what="공연" onRetry={shown.retry} />}
      {shown.status === 'ready' && !first && <EmptyState title="아직 등록된 공연이 없습니다" />}
      {first && <FeaturedPerformance key={first.id} performance={first} now={now} />}
      {groupByMonth(rest, now).map((group) => (
        <div key={group.key}>
          <p className="pb-2 pt-3 text-sm font-semibold text-ink-muted">{group.label}</p>
          <ul>{group.items.map((performance) => <PerformanceRow key={performance.id} performance={performance} now={now} />)}</ul>
        </div>
      ))}
    </HomeSection>
  );
}
