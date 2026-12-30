'use client';

import { useState } from 'react';
import Link from 'next/link';
import { HomeSection } from '@/components/home/HomeSection';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { SectionFailed } from '@/components/ui/SectionFailed';
import { buildMonthGrid, dayOf, formatDayLabel, markersByDay, monthRange, shiftMonth } from '@/lib/home/logic';
import type { CalendarEntry } from '@/lib/home/types';
import { kstToday } from '@/lib/time/kst';
import type { Load } from '@/lib/useLoad';

const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토'];
const MAX_ENTRIES = 5;

const DOT_CLASS: Record<CalendarEntry['kind'], string> = { PERFORMANCE: 'bg-brand', NOTICE: 'bg-warn' };
const KIND_LABEL: Record<CalendarEntry['kind'], string> = { PERFORMANCE: '공연', NOTICE: '공지 일정' };

export type Month = { year: number; month: number };

export function calendarPath({ year, month }: Month): string {
  const { from, to } = monthRange(year, month);
  return `/api/bff/public/calendar?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`;
}

type MonthCalendarProps = { shown: Month; calendar: Load<CalendarEntry[]>; now: Date; onMove: (month: Month) => void };

/**
 * 월간 달력과 일정. 공연과 공지 일정만 올린다(구인 마감은 넣지 않는다. 2026-09-08 결정).
 * 일정이 있는 날만 단추로 둔다. 서른한 개를 모두 단추로 두면 키보드로 지나가기 어렵다.
 */
export function MonthCalendar({ shown, calendar, now, onMove }: MonthCalendarProps) {
  const { year, month } = shown;
  // 고른 날과 펼침은 그 달에만 유효하다. 자정이 지나 저절로 달이 바뀌어도 31일이 2월로 따라가지 않는다.
  const monthKey = `${year}-${month}`;
  const [view, setView] = useState<{ monthKey: string; selected: number | null; expanded: boolean } | null>(null);
  const { selected, expanded } = view?.monthKey === monthKey ? view : { selected: null, expanded: false };
  const change = (next: { selected?: number | null; expanded?: boolean }) => setView({ monthKey, selected, expanded, ...next });
  const entries = calendar.data ?? [];
  const markers = markersByDay(entries);
  const current = kstToday(now);
  const today = current.year === year && current.month === month ? current.day : null;

  // 이번 달이면 지난 일정은 접어 두고 오늘부터 보인다.
  const listed = selected !== null ? entries.filter((entry) => dayOf(entry.at) === selected)
    : expanded ? entries
      : entries.filter((entry) => today === null || dayOf(entry.at) >= today).slice(0, MAX_ENTRIES);
  const hidden = selected === null ? entries.length - listed.length : 0;

  function move(delta: number) {
    setView(null);
    onMove(shiftMonth(year, month, delta));
  }

  function dayLabel(day: number, kinds: CalendarEntry['kind'][]): string {
    const counts = kinds.map((kind) => `${KIND_LABEL[kind]} ${entries.filter((e) => dayOf(e.at) === day && e.kind === kind).length}건`);
    return [`${month}월 ${day}일`, ...counts].join(', ');
  }

  return (
    <HomeSection id="schedule-heading" title="월간 일정">
      <div className="flex items-center justify-between">
        <button type="button" aria-label="이전 달" onClick={() => move(-1)} className="grid size-11 place-items-center text-xl text-ink-muted">‹</button>
        <p aria-live="polite" className="font-semibold tabular-nums">{year}년 {month}월</p>
        <button type="button" aria-label="다음 달" onClick={() => move(1)} className="grid size-11 place-items-center text-xl text-ink-muted">›</button>
      </div>
      <div aria-hidden="true" className="grid grid-cols-7 text-center text-xs text-ink-faint">{WEEKDAYS.map((day) => <span key={day}>{day}</span>)}</div>
      <div className="mt-1 grid grid-cols-7 text-sm tabular-nums">
        {buildMonthGrid(year, month).map((day, i) => {
          if (day === null) return <span key={i} />;
          const kinds = markers.get(day) ?? [];
          const isToday = day === today;
          const number = <span className={`grid size-7 place-items-center rounded-full ${selected === day ? 'bg-ink font-bold text-paper' : isToday ? 'font-bold text-brand ring-1 ring-brand' : ''}`}>{day}</span>;
          const shape = 'flex h-11 flex-col items-center justify-center';
          if (kinds.length === 0) {
            return <span key={i} aria-current={isToday ? 'date' : undefined} className={`${shape} pb-1.5 ${isToday ? '' : 'text-ink-muted'}`}>{number}</span>;
          }
          return (
            <button key={i} type="button" aria-label={dayLabel(day, kinds)} aria-pressed={selected === day} aria-current={isToday ? 'date' : undefined}
              onClick={() => change({ selected: selected === day ? null : day })} className={`${shape} gap-0.5 rounded-lg font-semibold hover:bg-surface-muted`}>
              {number}
              <span aria-hidden="true" className="flex h-1 gap-0.5">{kinds.map((kind) => <span key={kind} className={`size-1 rounded-full ${DOT_CLASS[kind]}`} />)}</span>
            </button>
          );
        })}
      </div>
      <p aria-hidden="true" className="flex gap-4 py-3 text-xs text-ink-muted">
        {(['PERFORMANCE', 'NOTICE'] as const).map((kind) => (
          <span key={kind} className="flex items-center gap-1.5"><span className={`size-1.5 rounded-full ${DOT_CLASS[kind]}`} />{KIND_LABEL[kind]}</span>
        ))}
      </p>

      {calendar.status === 'loading' && <ListSkeleton rows={2} />}
      {calendar.status === 'failed' && <SectionFailed what="일정" onRetry={calendar.retry} />}
      {calendar.status === 'ready' && (
        <>
          <p role="status" className={selected === null ? 'sr-only' : 'pb-2 text-sm font-semibold'}>
            {selected !== null && `${month}월 ${selected}일 일정 ${listed.length}건`}
          </p>
          {listed.length === 0 && (
            <p className="border-t border-line py-4 text-sm text-ink-muted">{entries.length === 0 ? `${month}월에는 일정이 없습니다.` : '이번 달에 남은 일정이 없습니다.'}</p>
          )}
          <ul aria-label="일정">
            {listed.map((entry) => (
              <li key={`${entry.kind}-${entry.id}`} className="relative flex gap-3 border-t border-line py-3 hover:bg-surface-muted/50">
                <span aria-hidden="true" className={`mt-2 size-1.5 shrink-0 rounded-full ${DOT_CLASS[entry.kind]}`} />
                <div className="min-w-0">
                  {entry.href
                    ? <Link href={entry.href} className="line-clamp-2 break-words text-sm font-medium after:absolute after:inset-0">{entry.title}</Link>
                    : <span className="line-clamp-2 break-words text-sm font-medium">{entry.title}</span>}
                  <p className="mt-0.5 text-[13px] text-ink-muted">{formatDayLabel(entry.at)}{entry.place && ` · ${entry.place}`}</p>
                </div>
              </li>
            ))}
          </ul>
          {selected === null && (hidden > 0 || expanded) && (
            <button type="button" aria-expanded={expanded} onClick={() => change({ expanded: !expanded })} className="min-h-11 text-sm font-semibold text-brand">
              {expanded ? '접기' : `이 달 일정 모두 보기 (${entries.length}건)`}
            </button>
          )}
        </>
      )}
    </HomeSection>
  );
}
