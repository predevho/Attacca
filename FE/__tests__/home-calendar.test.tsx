import { fireEvent, render, screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { MonthCalendar } from '@/components/home/MonthCalendar';
import type { CalendarEntry } from '@/lib/home/types';

const entry = (id: number, day: number, kind: CalendarEntry['kind'] = 'PERFORMANCE'): CalendarEntry => ({
  kind, id, title: `일정${id}`, at: `2027-01-${String(day).padStart(2, '0')}T19:30:00`, place: '홀', href: `/performances/${id}`,
});
const now = new Date('2027-01-10T12:00:00+09:00');
const show = (entries: CalendarEntry[], extra: Partial<Parameters<typeof MonthCalendar>[0]> = {}) => {
  const props = { shown: { year: 2027, month: 1 }, calendar: { data: entries, status: 'ready' as const, retry: vi.fn() }, now, onMove: vi.fn(), ...extra };
  return { ...render(<MonthCalendar {...props} />), props };
};
const titles = () => within(screen.getByRole('list', { name: '일정' })).queryAllByRole('link').map((link) => link.textContent);

describe('월간 달력', () => {
  it('일정이 있는 날만 단추이고 종류와 건수를 읽어 준다', () => {
    show([entry(1, 12), entry(2, 12, 'NOTICE'), entry(3, 20)]);
    expect(screen.getByRole('button', { name: '1월 12일, 공연 1건, 공지 일정 1건' })).toBeInTheDocument();
    expect(screen.queryAllByRole('button', { name: /^1월/ })).toHaveLength(2);
  });

  it('날을 누르면 그날 일정만, 다시 누르면 전부 보인다', () => {
    show([entry(1, 12), entry(3, 20)]);
    const day = screen.getByRole('button', { name: /1월 20일/ });
    fireEvent.click(day);
    expect(titles()).toEqual(['일정3']);
    expect(screen.getByRole('status')).toHaveTextContent('1월 20일 일정 1건');
    fireEvent.click(day);
    expect(titles()).toEqual(['일정1', '일정3']);
  });

  it('이번 달은 오늘부터 다섯 건만 보이고 모두 펼칠 수 있다', () => {
    show([entry(1, 3), ...[10, 11, 12, 13, 14, 15].map((day) => entry(day, day))]);
    expect(titles()).toEqual(['일정10', '일정11', '일정12', '일정13', '일정14']);
    fireEvent.click(screen.getByRole('button', { name: '이 달 일정 모두 보기 (7건)' }));
    expect(titles()).toHaveLength(7);
  });

  it('남은 일정이 없는 것과 일정이 아예 없는 것을 구분한다', () => {
    const { unmount } = show([entry(1, 3)]);
    expect(screen.getByText('이번 달에 남은 일정이 없습니다.')).toBeInTheDocument();
    unmount();
    show([]);
    expect(screen.getByText('1월에는 일정이 없습니다.')).toBeInTheDocument();
  });

  it('31일을 고른 뒤 달을 옮기면 선택을 풀어 다음 달 일정이 보인다', () => {
    const { rerender, props } = show([entry(1, 31)]);
    fireEvent.click(screen.getByRole('button', { name: /1월 31일/ }));
    fireEvent.click(screen.getByRole('button', { name: '다음 달' }));
    expect(props.onMove).toHaveBeenCalledWith({ year: 2027, month: 2 });
    rerender(<MonthCalendar {...props} shown={{ year: 2027, month: 2 }} calendar={{ ...props.calendar, data: [{ ...entry(9, 5), at: '2027-02-05T19:30:00' }] }} />);
    expect(titles()).toEqual(['일정9']);
  });

  it('다른 달에 갔다가 돌아오면 앞서 고른 날이 풀려 있다', () => {
    const { rerender, props } = show([entry(1, 12), entry(2, 20)]);
    fireEvent.click(screen.getByRole('button', { name: /1월 20일/ }));
    fireEvent.click(screen.getByRole('button', { name: '다음 달' }));
    rerender(<MonthCalendar {...props} shown={{ year: 2027, month: 2 }} calendar={{ ...props.calendar, data: [] }} />);
    rerender(<MonthCalendar {...props} />);
    expect(titles()).toEqual(['일정1', '일정2']);
  });

  it('고른 채로 자정이 지나 저절로 달이 바뀌어도 새 달 일정이 보인다', () => {
    const { rerender, props } = show([entry(1, 31)]);
    fireEvent.click(screen.getByRole('button', { name: /1월 31일/ }));
    rerender(<MonthCalendar {...props} shown={{ year: 2027, month: 2 }} now={new Date('2027-02-01T00:00:00+09:00')}
      calendar={{ ...props.calendar, data: [{ ...entry(9, 5), at: '2027-02-05T19:30:00' }] }} />);
    expect(titles()).toEqual(['일정9']);
  });

  it('오늘을 한국 날짜로 표시한다', () => {
    const { container } = show([], { now: new Date('2027-01-10T15:30:00Z') }); // 한국은 11일 0시 30분
    expect(container.querySelector('[aria-current="date"]')).toHaveTextContent('11');
  });

  it('실패를 "일정 없음"으로 보이지 않는다', () => {
    const retry = vi.fn();
    show([], { calendar: { data: null, status: 'failed', retry } });
    expect(screen.queryByText(/일정이 없습니다/)).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: '일정 다시 시도' }));
    expect(retry).toHaveBeenCalled();
  });
});
