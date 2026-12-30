import { part, SEOCHO } from './helpers/recruitment';
import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import { PostingRow } from '@/components/recruitment/PostingRow';
import type { Posting } from '@/lib/recruitment/types';

const options = [{ code: 'PIANO', label: '피아노' }];
const now = new Date('2026-12-29T15:00:00+09:00');
const posting: Posting = {
  id: 1, author: { id: 9, nickname: '홍길동', verified: true }, title: '피아노 반주자',
  description: null, parts: [part('PIANO', 2)], full: false, region: null, payType: null, location: '서울 서초', fee: '회당 7만 원',
  deadline: '2026-12-30T10:00:00', status: 'OPEN', closed: false, createdAt: '2026-08-01T00:00', updatedAt: '2026-08-01T00:00',
};
const show = (over: Partial<Posting> = {}) => render(<ul><PostingRow posting={{ ...posting, ...over }} options={options} now={now} /></ul>);

describe('PostingRow', () => {
  it('파트·인원, 마감, 보수, 지역, 작성자를 보여준다', () => {
    show();
    expect(screen.getByText('피아노 2명')).toBeInTheDocument();
    expect(screen.getByText('내일 마감')).toBeInTheDocument();
    expect(screen.getByText('회당 7만 원').parentElement).toHaveTextContent('회당 7만 원 · 서울 서초');
    expect(screen.getByRole('img', { name: '인증 연주자' })).toBeInTheDocument();
  });

  it('보수나 지역이 없으면 빈 구분점을 남기지 않는다', () => {
    show({ fee: null, location: null });
    expect(screen.getByText('보수 미기재').parentElement?.textContent).toBe('보수 미기재');
  });

  it('마감이 급하면 강조하고, 끝난 공고는 강조하지 않는다', () => {
    const { unmount } = show();
    expect(screen.getByText('내일 마감')).toHaveClass('text-danger');
    unmount();
    show({ closed: true });
    expect(screen.getByText('마감됨')).not.toHaveClass('text-danger');
  });

  it('인원이 다 차면 마감 대신 모집 완료를 보이고, 끝난 공고에는 마감됨을 보인다', () => {
    const filled = { parts: [part('PIANO', 2, 2)], full: true };
    const { unmount } = show(filled);
    expect(screen.getByText('모집 완료')).not.toHaveClass('text-danger');
    expect(screen.queryByText('내일 마감')).not.toBeInTheDocument();
    unmount();
    show({ ...filled, closed: true });
    expect(screen.getByText('마감됨')).toBeInTheDocument();
  });

  it('고른 지역과 보수 구분을 보여준다', () => {
    show({ region: SEOCHO, payType: 'UNPAID', fee: null });
    expect(screen.getByText('무급').parentElement).toHaveTextContent('무급 · 서울특별시 서초구');
  });

  it('제목이 상세로 가는 링크다', () => {
    show();
    expect(screen.getByRole('link', { name: '피아노 반주자' })).toHaveAttribute('href', '/recruitments/1');
  });
});
