import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createRef } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthorBadge } from '@/components/feed/AuthorBadge';
import { CommentComposer } from '@/components/feed/CommentComposer';
import { CommentRow } from '@/components/feed/CommentRow';
import { PhotoGrid } from '@/components/feed/PhotoGrid';
import { PostMenu } from '@/components/feed/PostMenu';
import { PostRow } from '@/components/feed/PostRow';
import { Avatar } from '@/components/ui/Avatar';
import type { AttachmentFile, Post } from '@/lib/feed/types';

const now = new Date('2026-12-29T15:00:00+09:00');
const photo = (id: number): AttachmentFile => ({ id, originalName: `IMG_${id}.jpg`, contentType: 'image/jpeg', size: 1, url: `/p${id}.jpg` });
const pdf: AttachmentFile = { id: 90, originalName: '악보.pdf', contentType: 'application/pdf', size: 1, url: '/a.pdf' };
const post = (over: Partial<Post> = {}): Post => ({
  id: 1, author: { id: 5, nickname: '윤서아', verified: true, profileImageUrl: null }, content: '리허설을 마쳤어요',
  likeCount: 3, commentCount: 2, likedByMe: false, createdAt: '2026-12-29T14:32:00', updatedAt: '2026-12-29T14:32:00', ...over,
});
const row = (over: Partial<Post> = {}) => render(<ul><PostRow account={1} post={post(over)} now={now} /></ul>);

describe('AuthorBadge', () => {
  it('인증 연주자에만 표시가 붙는다', () => {
    const { rerender } = render(<AuthorBadge author={{ nickname: '연주자', verified: true }} />);
    expect(screen.getByRole('img', { name: '인증 연주자' })).toBeInTheDocument();
    rerender(<AuthorBadge author={{ nickname: '연주자', verified: false }} />);
    expect(screen.queryByRole('img')).not.toBeInTheDocument();
  });
});

describe('Avatar', () => {
  const member = { id: 5, nickname: '윤서아', profileImageUrl: '/face.png' };

  it('사진이 없거나 불러오지 못하면 두 글자를 쓰고, 주소가 바뀌면 다시 시도한다', () => {
    const { container, rerender } = render(<Avatar member={member} />);
    expect(container.querySelector('img')).toHaveAttribute('src', '/face.png');
    fireEvent.error(container.querySelector('img')!);
    expect(container.textContent).toBe('윤서');
    rerender(<Avatar member={{ ...member, profileImageUrl: '/new.png' }} />);
    expect(container.querySelector('img')).toHaveAttribute('src', '/new.png');
    rerender(<Avatar member={{ ...member, profileImageUrl: null }} />);
    expect(container.textContent).toBe('윤서');
  });

  it('닉네임이 바뀌어도 색은 그대로다', () => {
    const { container, rerender } = render(<Avatar member={{ id: 6, nickname: '가나' }} />);
    const before = container.firstElementChild!.className;
    rerender(<Avatar member={{ id: 6, nickname: '다라' }} />);
    expect(container.firstElementChild!.className).toBe(before);
    expect(before).toContain('bg-avatar-2');
  });
});

describe('PostRow', () => {
  it('사람, 시각, 본문, 숫자를 보여준다', () => {
    row();
    expect(screen.getByText('윤서아')).toBeInTheDocument();
    expect(screen.getByTitle('2026년 12월 29일 (화) 14:32')).toHaveTextContent('28분 전');
    expect(screen.getByRole('button', { name: '좋아요 3개' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '댓글 2개 보기' })).toHaveAttribute('href', '/feed/1');
  });

  it('링크 이름은 긴 글의 앞부분과 첨부 수다', () => {
    row({ content: `첫 줄\n\n${'가'.repeat(100)}`, attachments: [photo(1), photo(2), pdf] });
    expect(screen.getByRole('link', { name: `윤서아: 첫 줄 ${'가'.repeat(56)}…, 사진 2장, 파일 1개` })).toBeInTheDocument();
    expect(screen.getByText('파일 1개')).toBeInTheDocument();
  });

  it('좋아요 단추는 링크 밖에 있다', () => {
    row();
    expect(screen.getByRole('button', { name: '좋아요 3개' }).closest('a')).toBeNull();
  });

  describe('더 보기', () => {
    const heights = (scroll: number, client: number) => {
      vi.spyOn(HTMLElement.prototype, 'scrollHeight', 'get').mockReturnValue(scroll);
      vi.spyOn(HTMLElement.prototype, 'clientHeight', 'get').mockReturnValue(client);
    };
    afterEach(() => { vi.restoreAllMocks(); });

    it('글이 잘렸을 때만 보인다', () => {
      heights(400, 200);
      row();
      expect(screen.getByText('더 보기')).toBeInTheDocument();
    });
    it('다 보이면 없다', () => {
      heights(200, 200);
      row();
      expect(screen.queryByText('더 보기')).not.toBeInTheDocument();
    });
  });
});

describe('PhotoGrid', () => {
  it('한 장이면 번호를 붙이지 않고, 여러 장이면 몇 번째인지 읽힌다', () => {
    const { rerender } = render(<PhotoGrid photos={[photo(1)]} nickname="윤서아" />);
    expect(screen.getByRole('img', { name: '윤서아 님이 올린 사진' })).toBeInTheDocument();
    rerender(<PhotoGrid photos={[photo(1), photo(2), photo(3)]} nickname="윤서아" />);
    expect(screen.getByRole('img', { name: '윤서아 님이 올린 사진 3/3' })).toBeInTheDocument();
  });

  it('네 장까지는 모두 보이고, 다섯 장이면 마지막 칸에 +1을 쓴다', () => {
    const { rerender } = render(<PhotoGrid photos={[1, 2, 3, 4].map(photo)} nickname="가" />);
    expect(screen.getAllByRole('img')).toHaveLength(4);
    expect(screen.queryByText(/^\+/)).not.toBeInTheDocument();
    rerender(<PhotoGrid photos={[1, 2, 3, 4, 5].map(photo)} nickname="가" />);
    expect(screen.getAllByRole('img')).toHaveLength(4);
    expect(screen.getByText('+1')).toBeInTheDocument();
  });

  it('열 수 있을 때는 몇 번째 사진을 눌렀는지 알린다', () => {
    const onOpen = vi.fn();
    render(<PhotoGrid photos={[photo(1), photo(2)]} nickname="가" onOpen={onOpen} />);
    fireEvent.click(screen.getByRole('button', { name: '가 님이 올린 사진 2/2 크게 보기' }));
    expect(onOpen).toHaveBeenCalledWith(1);
  });

  it('사진이 없으면 아무것도 그리지 않는다', () => {
    expect(render(<PhotoGrid photos={[]} nickname="가" />).container).toBeEmptyDOMElement();
  });
});

describe('CommentRow', () => {
  const comment = { id: 9, postId: 1, author: { id: 5, nickname: '댓쓴이', verified: false }, content: '댓글이다', likeCount: 0, likedByMe: false, createdAt: '2026-12-28T10:00:00' };
  it('지울 수 있을 때만 삭제가 있고, 누구의 댓글인지 읽힌다', () => {
    const onDelete = vi.fn();
    const { rerender } = render(<ul><CommentRow account={1} comment={comment} now={now} onDelete={onDelete} /></ul>);
    fireEvent.click(screen.getByRole('button', { name: '댓쓴이 님의 댓글 삭제' }));
    expect(onDelete).toHaveBeenCalledOnce();
    rerender(<ul><CommentRow account={1} comment={comment} now={now} /></ul>);
    expect(screen.queryByRole('button', { name: /삭제/ })).not.toBeInTheDocument();
  });
});

describe('PostMenu', () => {
  it('펼쳐서 고르면 닫히고 초점은 메뉴 단추로 돌아온다', () => {
    const onEdit = vi.fn();
    render(<PostMenu disabled={false} onEdit={onEdit} onDelete={vi.fn()} />);
    const button = screen.getByRole('button', { name: '글 메뉴' });
    expect(screen.queryByRole('button', { name: '수정' })).not.toBeInTheDocument();
    fireEvent.click(button);
    fireEvent.click(screen.getByRole('button', { name: '수정' }));
    expect(onEdit).toHaveBeenCalledOnce();
    expect(button).toHaveFocus();
    expect(button).toHaveAttribute('aria-expanded', 'false');
  });

  it('Esc와 바깥 누르기로 닫힌다. 고칠 수 없으면 수정이 없다', () => {
    render(<PostMenu disabled={false} onDelete={vi.fn()} />);
    const button = screen.getByRole('button', { name: '글 메뉴' });
    fireEvent.click(button);
    expect(screen.getByRole('button', { name: '삭제' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '수정' })).not.toBeInTheDocument();
    fireEvent.keyDown(document, { key: 'Escape' });
    expect(button).toHaveAttribute('aria-expanded', 'false');
    fireEvent.click(button);
    fireEvent.pointerDown(document.body);
    expect(button).toHaveAttribute('aria-expanded', 'false');
  });
});

describe('CommentComposer', () => {
  let finish!: (problem: string | null) => void;
  const onSubmit = vi.fn(() => new Promise<string | null>((resolve) => { finish = resolve; }));
  const input = () => screen.getByRole('textbox', { name: '댓글' });
  beforeEach(() => {
    onSubmit.mockClear();
    render(<CommentComposer inputRef={createRef()} onSubmit={onSubmit} />);
  });

  it('빈칸만 있으면 보내지 않는다', () => {
    fireEvent.change(input(), { target: { value: '  \n ' } });
    fireEvent.click(screen.getByRole('button', { name: '등록' }));
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('보내는 동안 고치거나 다시 보낼 수 없고, 성공하면 비운다', async () => {
    fireEvent.change(input(), { target: { value: ' 좋네요 ' } });
    fireEvent.click(screen.getByRole('button', { name: '등록' }));
    expect(onSubmit).toHaveBeenCalledWith('좋네요');
    expect(input()).toHaveAttribute('readonly');
    fireEvent.click(screen.getByRole('button', { name: '등록 중…' }));
    expect(onSubmit).toHaveBeenCalledOnce();
    finish(null);
    await waitFor(() => expect(input()).toHaveValue(''));
  });

  it('실패하면 쓴 글을 남기고 입력칸에 이유를 잇는다', async () => {
    fireEvent.change(input(), { target: { value: '좋네요' } });
    fireEvent.click(screen.getByRole('button', { name: '등록' }));
    finish('잠시 후 다시');
    expect(await screen.findByRole('alert')).toHaveTextContent('잠시 후 다시');
    expect(input()).toHaveValue('좋네요');
    expect(input()).toHaveAccessibleDescription(/잠시 후 다시/);
  });

  it('Enter는 줄바꿈이고 보내지 않는다', async () => {
    await userEvent.type(input(), '첫 줄{Enter}둘째 줄');
    expect(input()).toHaveValue('첫 줄\n둘째 줄');
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('한글을 조합하는 중의 Enter도 가로채거나 보내지 않는다', () => {
    fireEvent.compositionStart(input());
    fireEvent.change(input(), { target: { value: '좋네' } });
    // 막지 않았으면 true다. 막으면 조합이 깨진다.
    expect(fireEvent.keyDown(input(), { key: 'Enter', isComposing: true, keyCode: 229 })).toBe(true);
    fireEvent.compositionEnd(input());
    expect(input()).toHaveValue('좋네');
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('높이를 알려 초점이 가리지 않게 하고, 떠나면 지운다', () => {
    expect(document.documentElement.style.getPropertyValue('--bottom-bar')).toBe('0px'); // jsdom에는 배치가 없다
    cleanup();
    expect(document.documentElement.style.getPropertyValue('--bottom-bar')).toBe('');
  });

  it('글자 수는 한도에 가까워질 때만 보인다', () => {
    fireEvent.change(input(), { target: { value: '가'.repeat(399) } });
    expect(screen.queryByText('399/500자')).not.toBeInTheDocument();
    fireEvent.change(input(), { target: { value: '가'.repeat(400) } });
    expect(screen.getByText('400/500자')).toBeInTheDocument();
  });
});
