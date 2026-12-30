import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const push = vi.fn();
const replace = vi.fn();
vi.mock('next/navigation', () => ({ useRouter: () => ({ push, replace, back: vi.fn() }), useParams: () => ({ id: '1' }) }));
const getBff = vi.fn();
const postBff = vi.fn();
const putBff = vi.fn();
const deleteBff = vi.fn();
vi.mock('@/lib/api', () => ({
  getBff: (...a: unknown[]) => getBff(...a), postBff: (...a: unknown[]) => postBff(...a),
  putBff: (...a: unknown[]) => putBff(...a), deleteBff: (...a: unknown[]) => deleteBff(...a),
}));

import FeedDetailPage from '@/app/feed/[id]/page';

import { likeStore } from '@/lib/feed/likeStore';

const post = {
  id: 1, author: { id: 5, nickname: '글쓴이', verified: false }, content: '상세본문', likeCount: 0, commentCount: 1,
  likedByMe: false, createdAt: '2026-12-01T10:00:00', updatedAt: '2026-12-01T10:00:00',
};
const comment = (id: number, over = {}) => ({ id, postId: 1, author: { id: 5, nickname: '댓쓴이', verified: false }, content: `댓글${id}`, likeCount: 0, likedByMe: false, createdAt: '2026-12-01T10:00:00', ...over });
const ok = (data: unknown) => ({ ok: true, status: 200, data, message: null });
const fail = (status: number, message: string | null = null) => ({ ok: false, status, message });
const COMMENTS = '/api/bff/feed/posts/1/comments';

/** 경로별 응답. Promise를 넣으면 시험이 원하는 때에 끝낼 수 있다. */
let replies: Record<string, unknown>;
function later() {
  let finish!: (value: unknown) => void;
  const promise = new Promise((resolve) => { finish = resolve; });
  return { promise, finish: async (value: unknown) => { await act(async () => { finish(value); await promise; }); } };
}

beforeEach(() => {
  likeStore.clear();
  vi.clearAllMocks();
  vi.restoreAllMocks();
  Element.prototype.scrollIntoView = vi.fn();
  vi.spyOn(window, 'confirm').mockReturnValue(true);
  replies = {
    '/api/bff/me/identity': ok({ id: 5, nickname: '나', role: 'USER', verified: false }),
    '/api/bff/feed/posts/1': ok(post),
    [COMMENTS]: ok({ items: [comment(9)], nextCursor: null }),
  };
  getBff.mockImplementation(async (path: string) => replies[path] ?? fail(500));
});

const open = () => render(<FeedDetailPage />);
const texts = () => screen.getAllByText(/^댓글\d+$/).map((el) => el.textContent);
async function write(content: string) {
  fireEvent.change(await screen.findByRole('textbox', { name: '댓글' }), { target: { value: content } });
  fireEvent.click(screen.getByRole('button', { name: '등록' }));
}
async function choose(name: string) {
  fireEvent.click(await screen.findByRole('button', { name: '글 메뉴' }));
  fireEvent.click(screen.getByRole('button', { name }));
}

describe('글 불러오기', () => {
  it('404만 없는 글이라고 한다', async () => {
    replies['/api/bff/feed/posts/1'] = fail(404);
    open();
    expect(await screen.findByText('삭제되었거나 없는 게시글입니다.')).toBeInTheDocument();
  });

  it('서버 오류면 다시 시도해 이어 볼 수 있다', async () => {
    replies['/api/bff/feed/posts/1'] = fail(500);
    open();
    const retry = await screen.findByRole('button', { name: '다시 시도' });
    expect(screen.queryByText(/없는 게시글/)).not.toBeInTheDocument();
    replies['/api/bff/feed/posts/1'] = ok(post);
    fireEvent.click(retry);
    expect(await screen.findByText('상세본문')).toBeInTheDocument();
  });

  it('다시 읽는 동안에는 또 누를 수 없다', async () => {
    replies['/api/bff/feed/posts/1'] = fail(500);
    open();
    const { promise, finish } = later();
    const retry = await screen.findByRole('button', { name: '다시 시도' });
    replies['/api/bff/feed/posts/1'] = promise;
    fireEvent.click(retry);
    expect(screen.queryByRole('button', { name: '다시 시도' })).not.toBeInTheDocument();
    await finish(fail(500));
    expect(screen.getByRole('button', { name: '다시 시도' })).toBeInTheDocument();
  });

  it('고친 글에만 수정됨을 붙인다', async () => {
    const { unmount } = open();
    await screen.findByText('상세본문');
    expect(screen.queryByText('수정됨')).not.toBeInTheDocument();
    unmount();
    replies['/api/bff/feed/posts/1'] = ok({ ...post, updatedAt: '2026-12-01T11:00:00' });
    open();
    expect(await screen.findByText('수정됨')).toBeInTheDocument();
  });

  it('남의 글에는 메뉴가 없고, 관리자는 삭제만 할 수 있다', async () => {
    replies['/api/bff/me/identity'] = ok({ id: 7, nickname: '남', role: 'USER', verified: false });
    const { unmount } = open();
    await screen.findByText('댓글9');
    expect(screen.queryByRole('button', { name: '글 메뉴' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /댓글 삭제/ })).not.toBeInTheDocument();
    unmount();
    replies['/api/bff/me/identity'] = ok({ id: 7, nickname: '관리', role: 'ADMIN', verified: false });
    open();
    fireEvent.click(await screen.findByRole('button', { name: '글 메뉴' }));
    expect(screen.queryByRole('button', { name: '수정' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: '삭제' })).toBeInTheDocument();
  });
});

describe('글 고치기와 지우기', () => {
  it('저장하는 동안 잠그고, 실패하면 고친 내용을 남긴다', async () => {
    open();
    await choose('수정');
    const box = screen.getByRole('textbox', { name: '게시글 내용' });
    const { promise, finish } = later();
    putBff.mockReturnValueOnce(promise);
    fireEvent.change(box, { target: { value: '고친 글' } });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    expect(box).toHaveAttribute('readonly');
    expect(screen.getByRole('button', { name: '취소' })).toBeDisabled();
    await finish(fail(500, '잠시 후'));
    expect(screen.getByRole('alert')).toHaveTextContent('잠시 후');
    expect(box).toHaveValue('고친 글');

    putBff.mockResolvedValueOnce(ok({ ...post, content: '고친 글' }));
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => expect(screen.queryByRole('textbox', { name: '게시글 내용' })).not.toBeInTheDocument());
    expect(screen.getByText('고친 글')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '글 메뉴' })).toHaveFocus();
  });

  it.each([['수정 응답이 늦게 와도', 1, true], ['수정 응답이 먼저 와도', 2, false]])('%s 그사이 쓴 댓글을 한 번만 센다', async (_name, countInReply, commentFirst) => {
    const edit = later();
    const reply = later();
    putBff.mockReturnValue(edit.promise);
    postBff.mockReturnValue(reply.promise);
    open();
    await choose('수정');
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await write('댓글50');
    const finishEdit = () => edit.finish(ok({ ...post, content: '고친 글', commentCount: countInReply }));
    const finishComment = () => reply.finish(ok(comment(50)));
    if (commentFirst) { await finishComment(); await finishEdit(); } else { await finishEdit(); await finishComment(); }
    expect(screen.getByText('고친 글')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '댓글 2개, 댓글 쓰기' })).toBeInTheDocument();
  });

  it('지운 글로 뒤로 갈 수 없게 목록으로 바꿔 보낸다', async () => {
    deleteBff.mockResolvedValue(ok(null));
    open();
    await choose('삭제');
    await waitFor(() => expect(replace).toHaveBeenCalledWith('/feed'));
    expect(push).not.toHaveBeenCalled();
    expect(screen.getByRole('button', { name: '글 메뉴' })).toBeDisabled();
  });

  it('지우기를 기다리다 떠났으면 끌고 가지 않는다', async () => {
    const { promise, finish } = later();
    deleteBff.mockReturnValue(promise);
    const { unmount } = open();
    await choose('삭제');
    unmount();
    await finish(ok(null));
    expect(replace).not.toHaveBeenCalled();
  });

  it('확인을 취소하면 보내지 않고, 실패하면 알리고 다시 할 수 있다', async () => {
    vi.spyOn(window, 'confirm').mockReturnValueOnce(false);
    deleteBff.mockResolvedValue(fail(500));
    open();
    await choose('삭제');
    expect(deleteBff).not.toHaveBeenCalled();
    await choose('삭제');
    expect(await screen.findByRole('alert')).toHaveTextContent('삭제하지 못했습니다');
    expect(screen.getByRole('button', { name: '글 메뉴' })).toBeEnabled();
  });
});

describe('댓글', () => {
  it('읽지 않은 댓글이 남아 있으면 내 댓글은 그 아래에 놓이고, 이어 읽은 댓글은 위로 들어온다', async () => {
    replies[COMMENTS] = ok({ items: [comment(1), comment(2)], nextCursor: 2 });
    replies[`${COMMENTS}?cursor=2`] = ok({ items: [comment(3), comment(4)], nextCursor: 4 });
    replies[`${COMMENTS}?cursor=4`] = ok({ items: [comment(5), comment(50)], nextCursor: null });
    postBff.mockResolvedValue(ok(comment(50)));
    open();
    await screen.findByText('댓글2');
    await write('댓글50');
    await screen.findByText('댓글50');
    expect(texts()).toEqual(['댓글1', '댓글2', '댓글50']);
    const more = screen.getByRole('button', { name: '댓글 더 보기' });
    expect(more.compareDocumentPosition(screen.getByText('댓글50')) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();

    fireEvent.click(more);
    await screen.findByText('댓글4');
    expect(texts()).toEqual(['댓글1', '댓글2', '댓글3', '댓글4', '댓글50']);
    fireEvent.click(screen.getByRole('button', { name: '댓글 더 보기' }));
    await screen.findByText('댓글5');
    expect(texts()).toEqual(['댓글1', '댓글2', '댓글3', '댓글4', '댓글5', '댓글50']); // 두 번 나오지 않는다
    expect(screen.queryByRole('button', { name: '댓글 더 보기' })).not.toBeInTheDocument();
  });

  it('첫 댓글 조회가 늦어도 그사이 쓴 댓글이 사라지지 않는다', async () => {
    const { promise, finish } = later();
    replies[COMMENTS] = promise;
    postBff.mockResolvedValue(ok(comment(50)));
    open();
    await write('댓글50');
    await screen.findByText('댓글50');
    await finish(ok({ items: [comment(9)], nextCursor: null }));
    expect(texts()).toEqual(['댓글9', '댓글50']);
  });

  it('지운 댓글은 앞서 보낸 조회가 늦게 와도 되살아나지 않는다', async () => {
    const { promise, finish } = later();
    replies[COMMENTS] = promise;
    postBff.mockResolvedValue(ok(comment(50)));
    deleteBff.mockResolvedValue(ok(null));
    open();
    await write('댓글50');
    fireEvent.click(await screen.findByRole('button', { name: '댓쓴이 님의 댓글 삭제' }));
    await waitFor(() => expect(screen.queryByText('댓글50')).not.toBeInTheDocument());
    await finish(ok({ items: [comment(9), comment(50)], nextCursor: null }));
    expect(texts()).toEqual(['댓글9']);
  });

  it('쓰고 지우면 글의 댓글 수도 바뀐다. 좋아요는 그대로 둔다', async () => {
    postBff.mockResolvedValue(ok(comment(50)));
    deleteBff.mockResolvedValue(ok(null));
    open();
    await screen.findByText('댓글9');
    await write('댓글50');
    expect(await screen.findByRole('button', { name: '댓글 2개, 댓글 쓰기' })).toBeInTheDocument();
    fireEvent.click(screen.getAllByRole('button', { name: '댓쓴이 님의 댓글 삭제' })[0]);
    expect(await screen.findByRole('button', { name: '댓글 1개, 댓글 쓰기' })).toBeInTheDocument();
    expect(texts()).toEqual(['댓글50']);
  });

  it('좋아요가 늦게 실패해도 그사이 늘어난 댓글 수를 되돌리지 않는다', async () => {
    const { promise, finish } = later();
    postBff.mockImplementation((path: string) => path.endsWith('/like') ? promise : Promise.resolve(ok(comment(50))));
    open();
    await screen.findByText('댓글9');
    fireEvent.click(within(screen.getByRole('article')).getByRole('button', { name: '좋아요 0개' }));
    await write('댓글50');
    await screen.findByText('댓글50');
    await finish(fail(409));
    expect(screen.getByRole('button', { name: '댓글 2개, 댓글 쓰기' })).toBeInTheDocument();
    expect(within(screen.getByRole('article')).getByRole('button', { name: '좋아요 0개' })).toBeInTheDocument();
  });

  it('방금 쓴 댓글의 좋아요는 서버 목록에서 다시 만나도 이어진다', async () => {
    replies[COMMENTS] = ok({ items: [comment(1)], nextCursor: 1 });
    replies[`${COMMENTS}?cursor=1`] = ok({ items: [comment(50)], nextCursor: null });
    const like = later();
    postBff.mockImplementation((path: string) => path.endsWith('/like') ? like.promise : Promise.resolve(ok(comment(50))));
    open();
    await screen.findByText('댓글1');
    await write('댓글50');
    const mine = () => within(screen.getByText('댓글50').closest('li')!);
    await screen.findByText('댓글50');
    fireEvent.click(mine().getByRole('button', { name: '좋아요 0개' }));
    fireEvent.click(screen.getByRole('button', { name: '댓글 더 보기' }));
    await waitFor(() => expect(screen.queryByRole('button', { name: '댓글 더 보기' })).not.toBeInTheDocument());
    await like.finish(ok(null));
    expect(mine().getByRole('button', { name: '좋아요 1개' })).toHaveAttribute('aria-pressed', 'true');
  });

  it('댓글을 못 불러오면 없다고 하지 않고 다시 시도하게 한다', async () => {
    replies[COMMENTS] = fail(500);
    open();
    expect(await screen.findByText(/댓글을 불러오지 못했습니다/)).toBeInTheDocument();
    expect(screen.queryByText(/첫 댓글을/)).not.toBeInTheDocument();
    replies[COMMENTS] = ok({ items: [], nextCursor: null });
    fireEvent.click(screen.getByRole('button', { name: '다시 시도' }));
    expect(await screen.findByText('첫 댓글을 남겨 보세요.')).toBeInTheDocument();
  });

  it('댓글 수를 누르면 입력칸으로 간다', async () => {
    open();
    fireEvent.click(await screen.findByRole('button', { name: '댓글 1개, 댓글 쓰기' }));
    expect(screen.getByRole('textbox', { name: '댓글' })).toHaveFocus();
  });
});
