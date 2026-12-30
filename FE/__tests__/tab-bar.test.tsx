import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, within } from '@testing-library/react';

let pathname = '/';
vi.mock('next/navigation', () => ({ usePathname: () => pathname }));

import { TabBar } from '@/components/layout/TabBar';

beforeEach(() => { pathname = '/'; });

describe('TabBar', () => {
  it('다섯 화면으로 가는 링크를 순서대로 보여준다', () => {
    render(<TabBar />);
    const links = within(screen.getByRole('navigation', { name: '하단 메뉴' })).getAllByRole('link');
    expect(links.map((l) => [l.textContent, l.getAttribute('href')])).toEqual([
      ['홈', '/'], ['피드', '/feed'], ['공연', '/performances'], ['구인', '/recruitments'], ['채팅', '/chat'],
    ]);
  });

  it('하위 화면에서도 지금 있는 탭 하나만 표시한다', () => {
    pathname = '/recruitments/3/edit';
    render(<TabBar />);
    const current = screen.getAllByRole('link').filter((l) => l.getAttribute('aria-current') === 'page');
    expect(current.map((l) => l.textContent)).toEqual(['구인']);
  });

  it('채팅방과 가입 화면에서는 그리지 않는다', () => {
    pathname = '/chat/3';
    const { container, rerender } = render(<TabBar />);
    expect(container).toBeEmptyDOMElement();
    pathname = '/signup';
    rerender(<TabBar />);
    expect(container).toBeEmptyDOMElement();
  });
});
