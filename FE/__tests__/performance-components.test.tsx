import { describe, it, expect } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { PerformanceRow } from '@/components/performance/PerformanceRow';
import type { Performance } from '@/lib/performance/types';

const now = new Date('2026-12-29T15:00:00+09:00');
const perf: Performance = {
  id: 1, organizer: { nickname: '연주자', verified: true }, title: '겨울 리사이틀',
  description: null, performedAt: '2027-01-04T19:30:00', venue: '예술의전당', program: null,
  ticketInfo: '전석 3만 원', ticketUrl: null, posterImageUrl: 'http://x/p.png', cancellation: null, previousSchedules: [], createdAt: 'x',
};
const show = (over: Partial<Performance> = {}, lead = false) =>
  render(<ul><PerformanceRow performance={{ ...perf, ...over }} now={now} lead={lead} /></ul>);

describe('PerformanceRow', () => {
  it('날짜, 시각, 남은 날, 제목, 장소, 주최자를 보여준다', () => {
    const { container } = show();
    expect(container.querySelector('time')).toHaveTextContent('1월 4일 월요일');
    expect(screen.getByText('6일 뒤')).toBeInTheDocument();
    expect(screen.getByText(/19:30/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '겨울 리사이틀' })).toHaveAttribute('href', '/performances/1');
    expect(screen.getByText('예술의전당')).toBeInTheDocument();
    expect(screen.getByText('연주자')).toBeInTheDocument();
  });

  it('포스터가 없거나 불러오지 못하면 빈 칸을 남기지 않는다', () => {
    const { container, unmount } = show({ posterImageUrl: null });
    expect(container.querySelector('img')).toBeNull();
    unmount();
    const broken = show({}, true);
    fireEvent.error(broken.container.querySelector('img')!);
    expect(broken.container.querySelector('img')).toBeNull();
    // 크게 보여주던 공연도 보통 줄로 돌아간다.
    expect(screen.queryByText('전석 3만 원')).not.toBeInTheDocument();
  });

  it('크게 보여줘도 같은 내용을 두 번 그리지 않는다', () => {
    show({}, true);
    expect(screen.getAllByRole('link')).toHaveLength(1);
    expect(screen.getByText('전석 3만 원')).toBeInTheDocument();
    expect(screen.getAllByText('예술의전당')).toHaveLength(1);
  });
});
