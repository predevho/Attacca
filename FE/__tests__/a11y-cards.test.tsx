import { part } from './helpers/recruitment';
import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import { PostRow } from '@/components/feed/PostRow';
import { PostingRow } from '@/components/recruitment/PostingRow';
import { PerformanceRow } from '@/components/performance/PerformanceRow';
import type { Post } from '@/lib/feed/types';
import type { Posting } from '@/lib/recruitment/types';
import type { Performance } from '@/lib/performance/types';

/**
 * 카드 3종(피드·구인·공연)은 `<article onClick>`이라 마우스로만 열 수 있었다.
 * 키보드 사용자와 스크린리더 사용자는 상세로 갈 방법이 없다.
 * 세 카드가 같은 결함을 공유하므로 한 파일에서 같은 기준으로 단언한다.
 */

const post: Post = {
  id: 1, author: { id: 5, nickname: '글쓴이', verified: false },
  content: '리허설 일정 공유합니다', likeCount: 3, commentCount: 2, likedByMe: false,
  createdAt: '2026-08-02T00:00:00', updatedAt: '2026-08-02T00:00:00',
};
const posting: Posting = {
  id: 2, title: '첼로 구합니다', author: { id: 5, nickname: '글쓴이', verified: false },
  description: '함께 하실 분 찾습니다', parts: [part('CELLO', 1)], full: false, region: null, payType: null, location: '서울',
  deadline: '2026-12-01T00:00:00', closed: false, status: 'OPEN', fee: null,
  createdAt: '2026-08-02T00:00:00', updatedAt: '2026-08-02T00:00:00',
};
const performance: Performance = {
  id: 3, title: '가을 정기연주회', organizer: { id: 5, nickname: '글쓴이', verified: true },
  performedAt: '2026-11-01T19:30:00', venue: '예술의전당', description: '',
  program: '', ticketInfo: null, ticketUrl: null, posterImageUrl: null, cancellation: null, previousSchedules: [], createdAt: '2026-08-02T00:00:00', updatedAt: '2026-08-02T00:00:00',
};

describe('카드 키보드 접근', () => {
  it('피드 줄은 본문이 상세로 가는 링크다', () => {
    render(<ul><PostRow account={1} post={post} now={new Date()} /></ul>);
    expect(screen.getByRole('link', { name: '글쓴이: 리허설 일정 공유합니다' })).toHaveAttribute('href', '/feed/1');
  });

  it('구인 줄은 공고 제목이 상세로 가는 링크다', () => {
    render(<ul><PostingRow posting={posting} options={[]} now={new Date()} /></ul>);
    expect(screen.getByRole('link', { name: '첼로 구합니다' })).toHaveAttribute('href', '/recruitments/2');
  });

  it('공연 줄은 공연 제목이 상세로 가는 링크다', () => {
    render(<ul><PerformanceRow performance={performance} now={new Date()} /></ul>);
    expect(screen.getByRole('link', { name: '가을 정기연주회' })).toHaveAttribute('href', `/performances/${performance.id}`);
  });

  it('제목은 여전히 heading이다 — 링크를 넣어도 제목 훑기가 살아 있어야 한다', () => {
    render(<ul><PostingRow posting={posting} options={[]} now={new Date()} /></ul>);
    expect(screen.getByRole('heading', { name: '첼로 구합니다' })).toBeInTheDocument();
  });
});
