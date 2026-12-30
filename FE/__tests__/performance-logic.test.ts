import { describe, it, expect } from 'vitest';
import { toFormValues, validatePerformance } from '@/lib/performance/logic';
import { countdown, groupByMonth, performancePhase, scheduleHistory } from '@/lib/performance/schedule';
import type { Performance, PerformanceFormValues } from '@/lib/performance/types';

const base: PerformanceFormValues = {
  title: '공연', description: '', performedAt: '2026-09-01T19:30', venue: '홀', program: '', ticketInfo: '', ticketUrl: '',
};

describe('validatePerformance', () => {
  it('유효하면 null', () => expect(validatePerformance(base)).toBeNull());
  it('공연명 없으면 에러', () => expect(validatePerformance({ ...base, title: '  ' })).toEqual({ field: 'title', message: expect.stringMatching(/공연명/) }));
  it('장소 없으면 에러', () => expect(validatePerformance({ ...base, venue: '' })).toEqual({ field: 'venue', message: expect.stringMatching(/장소/) }));
  it('일시 없으면 에러', () => expect(validatePerformance({ ...base, performedAt: '' })).toEqual({ field: 'performedAt', message: expect.stringMatching(/일시/) }));
  it('공연명 100자 초과 에러', () => expect(validatePerformance({ ...base, title: 'a'.repeat(101) })).toEqual({ field: 'title', message: expect.stringMatching(/100자/) }));
  it('링크 500자 초과 에러', () => expect(validatePerformance({ ...base, ticketUrl: 'a'.repeat(501) })).toEqual({ field: 'ticketUrl', message: expect.stringMatching(/500자/) }));
});

describe('예매 링크와 수정 초기값', () => {
  it.each(['인터파크', 'javascript:alert(1)', 'example.com'])('%s는 링크로 받지 않는다', (ticketUrl) => {
    expect(validatePerformance({ ...base, ticketUrl })?.field).toBe('ticketUrl');
  });
  it('비었거나 http(s) 주소면 받는다', () => {
    expect(validatePerformance({ ...base, ticketUrl: '  ' })).toBeNull();
    expect(validatePerformance({ ...base, ticketUrl: ' https://example.com ' })).toBeNull();
  });
  it('없는 값은 빈칸으로, 일시는 분까지 채운다', () => {
    expect(toFormValues({ title: 'A', performedAt: '2026-09-01T19:30:00', venue: '홀', program: null, description: null, ticketInfo: null, ticketUrl: null } as Performance))
      .toEqual({ ...base, title: 'A' });
  });
});

describe('공연 시기', () => {
  const at = (kst: string) => new Date(`${kst}:00+09:00`);
  const start = '2027-01-04T19:30:00';

  it('시작 시각만 알므로, 시작한 날에는 끝났다고 하지 않는다', () => {
    expect(performancePhase(start, at('2027-01-04T19:29'))).toBe('upcoming');
    expect(performancePhase(start, at('2027-01-04T19:30'))).toBe('started');
    expect(performancePhase(start, at('2027-01-04T23:59'))).toBe('started');
    expect(performancePhase(start, at('2027-01-05T00:00'))).toBe('past');
  });

  it('남은 날은 한국 달력으로 14일까지만 센다', () => {
    expect(countdown(start, at('2027-01-04T00:00'))).toBe('오늘');
    expect(countdown(start, at('2027-01-03T23:59'))).toBe('내일');
    expect(countdown(start, at('2026-12-21T12:00'))).toBe('14일 뒤');
    expect(countdown(start, at('2026-12-20T12:00'))).toBeNull();
    expect(countdown(start, at('2027-01-05T12:00'))).toBeNull();
  });

  it('받은 순서를 지키며 달마다 묶고, 올해가 아니면 연도를 쓴다', () => {
    const items = ['2026-12-30', '2026-12-31', '2027-01-04', '2028-01-04'].map((d, id) => ({ id, performedAt: `${d}T19:30:00` }) as Performance);
    expect(groupByMonth(items, at('2026-12-29T12:00')).map((g) => [g.label, g.items.map((p) => p.id)]))
      .toEqual([['12월', [0, 1]], ['2027년 1월', [2]], ['2028년 1월', [3]]]);
  });
});

describe('scheduleHistory', () => {
  const now = { performedAt: '2027-03-16T19:30:00', venue: '롯데홀' };
  const history = (previousSchedules: Performance['previousSchedules']) => scheduleHistory({ ...now, previousSchedules } as Performance);

  it('바뀌지 않은 공연에는 이력이 없다', () => expect(history([])).toEqual([]));
  it('그때 바뀐 것만 담는다', () => {
    expect(history([
      { performedAt: '2027-03-16T19:30:00', venue: '예술의전당', changedAt: 'c' },
      { performedAt: '2027-03-09T19:30:00', venue: ' 예술의전당', changedAt: 'b' },
      { performedAt: '2027-03-02T19:30:00', venue: '금호아트홀', changedAt: 'a' },
    ])).toEqual([
      { before: '예술의전당', changedAt: 'c' },
      { before: '2027년 3월 9일 (화) 19:30', changedAt: 'b' },
      { before: '2027년 3월 2일 (화) 19:30 · 금호아트홀', changedAt: 'a' },
    ]);
  });
});
