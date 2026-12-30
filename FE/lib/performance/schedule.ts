import type { Performance } from '@/lib/performance/types';
import { daysUntil, fullDateTime, kstParts, kstTime, kstYear } from '@/lib/time/kst';

/** 이 날수까지만 "N일 뒤"를 쓴다. 더 멀면 날짜만으로 충분하다. */
const COUNTDOWN_DAYS = 14;

/**
 * 공연이 지금 어디쯤인지. 서버가 가진 것은 시작 시각뿐이라 끝난 시각은 알 수 없다.
 * 그래서 시작했다고 끝난 공연으로 다루지 않고, 날이 바뀌어야 지난 공연으로 본다.
 */
export type PerformancePhase = 'upcoming' | 'started' | 'past';

export function performancePhase(performedAt: string, now: Date): PerformancePhase {
  if (now.getTime() < kstTime(performedAt)) return 'upcoming';
  return daysUntil(performedAt, now) === 0 ? 'started' : 'past';
}

/** "오늘 / 내일 / 6일 뒤". 지났거나 멀면 null. */
export function countdown(performedAt: string, now: Date): string | null {
  const days = daysUntil(performedAt, now);
  if (days < 0 || days > COUNTDOWN_DAYS) return null;
  return days === 0 ? '오늘' : days === 1 ? '내일' : `${days}일 뒤`;
}

export type MonthGroup = { key: string; label: string; items: Performance[] };

/** 받은 순서를 지키며 달마다 묶는다. 올해가 아니면 연도도 쓴다. */
export function groupByMonth(items: Performance[], now: Date): MonthGroup[] {
  const groups: MonthGroup[] = [];
  for (const item of items) {
    const key = item.performedAt.slice(0, 7);
    const last = groups.at(-1);
    if (last?.key === key) { last.items.push(item); continue; }
    const { year, month } = kstParts(item.performedAt);
    groups.push({ key, label: `${year === kstYear(now) ? '' : `${year}년 `}${month}월`, items: [item] });
  }
  return groups;
}

export type ScheduleChange = { before: string; changedAt: string };

/** 바뀌기 전의 일정을 글로 쓴다. 일시와 장소 중 그때 바뀐 것만 담는다. 최근에 바뀐 것부터다. */
export function scheduleHistory({ performedAt, venue, previousSchedules }: Performance): ScheduleChange[] {
  return previousSchedules.map((previous, i) => {
    const next = i === 0 ? { performedAt, venue } : previousSchedules[i - 1];
    const before = [
      previous.performedAt !== next.performedAt && fullDateTime(previous.performedAt),
      previous.venue.trim() !== next.venue.trim() && previous.venue,
    ].filter(Boolean).join(' · ');
    return { before, changedAt: previous.changedAt };
  });
}
