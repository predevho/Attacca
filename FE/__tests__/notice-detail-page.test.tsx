import { describe, expect, it, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';

vi.mock('next/navigation', () => ({ useParams: () => ({ id: '3' }), useRouter: () => ({ back: vi.fn() }) }));
const getBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (path: string) => getBff(path) }));

import PublicNoticePage from '@/app/notices/[id]/page';

beforeEach(() => {
  vi.clearAllMocks();
  getBff.mockResolvedValue({ ok: true, data: {
    id: 3, type: 'NEWS', title: '공개 소식', content: '내용', scheduledAt: null,
    place: null, pinned: false, sourceName: '공연예술통합전산망', sourceUrl: 'https://example.com/source',
  } });
});

describe('PublicNoticePage', () => {
  it('출처가 있으면 안전한 원문 링크와 상세 내용을 보여준다', async () => {
    render(<PublicNoticePage />);
    expect(await screen.findByRole('heading', { name: '공개 소식' })).toBeInTheDocument();
    expect(screen.getByText(/공연예술통합전산망/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /원문 보기/ })).toHaveAttribute('href', 'https://example.com/source');
  });

  it('http(s)가 아닌 출처 URL은 링크로 렌더링하지 않는다', async () => {
    getBff.mockResolvedValue({ ok: true, data: {
      id: 3, type: 'NEWS', title: '공개 소식', content: '내용', scheduledAt: null,
      place: null, pinned: false, sourceName: '출처', sourceUrl: 'javascript:alert(1)',
    } });
    render(<PublicNoticePage />);
    await screen.findByRole('heading', { name: '공개 소식' });
    expect(screen.queryByRole('link', { name: /원문 보기/ })).not.toBeInTheDocument();
  });

  it('표지 사진을 보이고, 불러오지 못하면 뺀다', async () => {
    getBff.mockResolvedValue({ ok: true, data: { id: 3, type: 'NEWS', title: '소식', content: '내용', scheduledAt: null, place: null, coverImageUrl: '/cover.jpg', sourceName: null, sourceUrl: null } });
    const { container } = render(<PublicNoticePage />);
    await screen.findByRole('heading', { name: '소식' });
    const cover = container.querySelector('img[src="/cover.jpg"]')!;
    fireEvent.error(cover);
    expect(container.querySelector('img')).toBeNull();
  });

  it('없는 공지와 서버 오류를 구분한다', async () => {
    getBff.mockResolvedValue({ ok: false, status: 404, message: 'x' });
    const { unmount } = render(<PublicNoticePage />);
    expect(await screen.findByText('삭제되었거나 없는 공지입니다.')).toBeInTheDocument();
    unmount();
    getBff.mockResolvedValue({ ok: false, status: 502, message: 'x' });
    render(<PublicNoticePage />);
    expect(await screen.findByRole('button', { name: '다시 시도' })).toBeInTheDocument();
  });
});
