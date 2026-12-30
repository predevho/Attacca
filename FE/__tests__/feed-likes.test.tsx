import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const getBff = vi.fn();
const postBff = vi.fn();
const deleteBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (...a: unknown[]) => getBff(...a), postBff: (...a: unknown[]) => postBff(...a), deleteBff: (...a: unknown[]) => deleteBff(...a) }));

import { LikeButton } from '@/components/feed/LikeButton';
import { createLikeStore, likeStore, shownLike, type LikeKind, type SendResult } from '@/lib/feed/likeStore';
import type { Likeable } from '@/lib/feed/types';

const settle = () => new Promise((r) => setTimeout(r));
const item = (id: number, likedByMe = false): Likeable => ({ id, likedByMe, likeCount: 0 });

/** 보낸 요청과 확인하는 조회를 순서대로 모으고, 시험이 원하는 때에 끝낸다. */
function manual() {
  const calls: { key: string; liked: boolean; finish: (result: SendResult) => Promise<void> }[] = [];
  const reads: ((actual: boolean | null) => Promise<void>)[] = [];
  const store = createLikeStore({
    send: (kind: LikeKind, { id }, liked) => new Promise((resolve) => {
      calls.push({ key: `${kind}:${id}`, liked, finish: async (result) => { resolve(result); await settle(); } });
    }),
    read: () => new Promise((resolve) => { reads.push(async (actual) => { resolve(actual); await settle(); }); }),
  });
  return { calls, reads, store };
}

describe('좋아요를 보내는 순서', () => {
  it('빠르게 두 번 누르면 앞 요청이 끝난 뒤에 취소를 보낸다', async () => {
    const { calls, store } = manual();
    store.toggle('post', item(1), 1);
    store.toggle('post', item(1), 1);
    expect(calls).toHaveLength(1);
    expect(store.get('post', 1)?.wanted).toBe(false); // 화면은 바로 바뀐다

    await calls[0].finish('ok');
    expect(calls.map((c) => c.liked)).toEqual([true, false]);
    await calls[1].finish('ok');
    expect(store.get('post', 1)).toEqual({ wanted: false, confirmed: false, sending: false, failed: false });
  });

  it('세 번 누르면 마지막 상태가 보낸 것과 같으므로 더 보내지 않는다', async () => {
    const { calls, store } = manual();
    for (let i = 0; i < 3; i++) store.toggle('post', item(1), 1);
    await calls[0].finish('ok');
    expect(calls).toHaveLength(1);
    expect(store.get('post', 1)).toMatchObject({ wanted: true, sending: false });
  });

  it('실패하면 원래대로 되돌리고 알린다', async () => {
    const { calls, store } = manual();
    store.toggle('post', item(1), 1);
    await calls[0].finish('rejected');
    expect(store.get('post', 1)).toEqual({ wanted: false, confirmed: false, sending: false, failed: true });
  });

  it('좋아요는 성공하고 이어진 취소가 실패하면 좋아요한 상태로 되돌린다', async () => {
    const { calls, store } = manual();
    store.toggle('post', item(1), 1);
    store.toggle('post', item(1), 1);
    await calls[0].finish('ok');
    await calls[1].finish('rejected');
    expect(store.get('post', 1)).toMatchObject({ wanted: true, failed: true });
  });

  it('앞 요청이 실패해도 그사이 고른 마지막 상태를 보낸다(응답만 잃었을 수 있다)', async () => {
    const { calls, store } = manual();
    store.toggle('post', item(1), 1);
    store.toggle('post', item(1), 1);
    await calls[0].finish('unknown');
    expect(calls[1].liked).toBe(false);
    await calls[1].finish('ok');
    expect(store.get('post', 1)).toMatchObject({ wanted: false, failed: false });
  });

  it('번호가 같은 글과 댓글은 서로 기다리지 않는다', () => {
    const { calls, store } = manual();
    store.toggle('post', item(7), 1);
    store.toggle('comment', item(7, true), 1);
    expect(calls.map((c) => [c.key, c.liked])).toEqual([['post:7', true], ['comment:7', false]]);
  });

  it('다시 읽은 값이 더 새것이면 기록을 버리고, 읽는 사이 바뀐 기록은 남긴다', async () => {
    const { calls, store } = manual();
    store.toggle('post', item(1), 1);
    await calls[0].finish('ok');
    const since = store.mark();
    store.toggle('post', item(2), 1);
    await calls[1].finish('ok');
    store.toggle('post', item(3), 1);

    store.refreshed('post', [1, 2, 3], since);

    expect(store.get('post', 1)).toBeUndefined();
    expect(store.get('post', 2)).toMatchObject({ wanted: true });
    expect(store.get('post', 3)).toMatchObject({ wanted: true, sending: true });
  });
});

describe('응답을 받지 못한 좋아요', () => {
  it('서버를 다시 읽어 반영됐으면 좋아요한 상태로 둔다', async () => {
    const { calls, reads, store } = manual();
    store.toggle('post', item(1), 1);
    await calls[0].finish('unknown');
    expect(store.get('post', 1)).toMatchObject({ wanted: true, sending: true });
    await reads[0](true);
    expect(store.get('post', 1)).toEqual({ wanted: true, confirmed: true, sending: false, failed: false });
  });

  it.each([[false], [null]])('다시 읽은 값이 %s이면 되돌리고 알린다', async (actual) => {
    const { calls, reads, store } = manual();
    store.toggle('post', item(1), 1);
    await calls[0].finish('unknown');
    await reads[0](actual);
    expect(store.get('post', 1)).toEqual({ wanted: false, confirmed: false, sending: false, failed: true });
  });

  it('확인하는 사이 다시 누르면 읽은 값 대신 마지막 선택을 보낸다', async () => {
    const { calls, reads, store } = manual();
    store.toggle('post', item(1), 1);
    await calls[0].finish('unknown');
    store.toggle('post', item(1), 1);
    await reads[0](true);
    expect(calls.map((c) => c.liked)).toEqual([true, false]);
    await calls[1].finish('ok');
    expect(store.get('post', 1)).toMatchObject({ wanted: false, failed: false });
  });

  it('앞 요청의 결과를 모르는데 이어 보낸 취소가 거절되면 서버를 읽어 맞춘다', async () => {
    const { calls, reads, store } = manual();
    store.toggle('post', item(1), 1);
    store.toggle('post', item(1), 1);
    await calls[0].finish('unknown');
    await calls[1].finish('rejected');
    await reads[0](true);
    expect(store.get('post', 1)).toMatchObject({ wanted: true, failed: true });
  });
});

describe('계정이 바뀔 때', () => {
  it('기다리던 선택을 새 계정으로 보내지 않는다', async () => {
    const { calls, store } = manual();
    store.belongsTo(1);
    store.toggle('post', item(1), 1);
    store.toggle('post', item(1), 1);
    store.belongsTo(2);
    await calls[0].finish('ok');
    expect(calls).toHaveLength(1);
    expect(store.get('post', 1)).toBeUndefined();
  });

  it('같은 회원을 다시 알리면 이어서 보낸다', async () => {
    const { calls, store } = manual();
    store.belongsTo(1);
    store.toggle('post', item(1), 1);
    store.toggle('post', item(1), 1);
    store.belongsTo(1);
    await calls[0].finish('ok');
    expect(calls).toHaveLength(2);
  });

  it('버린 뒤 새로 누른 것은 앞 요청의 늦은 응답에 흔들리지 않는다', async () => {
    const { calls, store } = manual();
    store.toggle('post', item(1), 1);
    store.clear();
    store.toggle('post', item(1, true), 1);
    await calls[0].finish('rejected');
    expect(store.get('post', 1)).toMatchObject({ wanted: false, sending: true, failed: false });
  });
});

describe('보여줄 숫자', () => {
  const entry = { wanted: true, confirmed: true, sending: false, failed: false };
  it('내가 바꾼 만큼만 더하고 뺀다', () => {
    expect(shownLike({ likedByMe: false, likeCount: 3 }, entry)).toMatchObject({ liked: true, count: 4 });
    // 다시 읽은 값에 내 좋아요가 이미 들어 있으면 두 번 세지 않는다.
    expect(shownLike({ likedByMe: true, likeCount: 4 }, entry)).toMatchObject({ liked: true, count: 4 });
    expect(shownLike({ likedByMe: true, likeCount: 4 }, { ...entry, wanted: false })).toMatchObject({ liked: false, count: 3 });
  });
  it('0보다 작아지지 않는다', () => {
    expect(shownLike({ likedByMe: true, likeCount: 0 }, { ...entry, wanted: false }).count).toBe(0);
  });
});

describe('LikeButton', () => {
  beforeEach(() => { vi.clearAllMocks(); likeStore.clear(); });
  const post = { id: 3, likeCount: 2, likedByMe: false };

  it('무엇이 몇 개인지 이름으로 읽히고, 눌림은 aria-pressed로 전한다', async () => {
    postBff.mockResolvedValue({ ok: true });
    render(<LikeButton account={1} kind="post" item={post} />);
    expect(screen.getByRole('button', { name: '좋아요 2개' })).toHaveAttribute('aria-pressed', 'false');
    fireEvent.click(screen.getByRole('button'));
    expect(screen.getByRole('button', { name: '좋아요 3개' })).toHaveAttribute('aria-pressed', 'true');
    await waitFor(() => expect(postBff).toHaveBeenCalledWith('/api/bff/feed/posts/3/like', undefined, 1));
  });

  it('실패하면 숫자를 되돌리고 알린다. 다시 누르면 안내가 사라진다', async () => {
    postBff.mockResolvedValueOnce({ ok: false, status: 409 }).mockResolvedValue({ ok: true });
    render(<LikeButton account={1} kind="comment" item={post} />);
    fireEvent.click(screen.getByRole('button'));
    expect(await screen.findByRole('alert')).toHaveTextContent('반영하지 못했습니다');
    expect(screen.getByRole('button', { name: '좋아요 2개' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button'));
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    await waitFor(() => expect(postBff).toHaveBeenLastCalledWith('/api/bff/feed/comments/3/like', undefined, 1));
  });

  it('누구인지 모르면 누를 수 없다', () => {
    render(<LikeButton kind="post" item={post} account={undefined} />);
    fireEvent.click(screen.getByRole('button'));
    expect(postBff).not.toHaveBeenCalled();
  });

  it('보내는 사이 다른 회원의 화면에서 누르면 앞 회원의 남은 선택을 보내지 않는다', async () => {
    let finish!: (r: { ok: boolean }) => void;
    postBff.mockReturnValueOnce(new Promise((r) => { finish = r; })).mockResolvedValue({ ok: true });
    likeStore.toggle('post', post, 1);
    likeStore.toggle('post', post, 1);
    likeStore.toggle('post', { ...post, id: 4 }, 2);
    finish({ ok: true });
    await waitFor(() => expect(likeStore.get('post', 4)?.sending).toBe(false));
    expect(deleteBff).not.toHaveBeenCalled();
    expect(postBff).toHaveBeenLastCalledWith('/api/bff/feed/posts/4/like', undefined, 2);
  });

  it('목록의 단추가 사라지고 상세의 단추가 생겨도 순서를 지킨다', async () => {
    let finish!: (r: { ok: boolean }) => void;
    postBff.mockReturnValue(new Promise((r) => { finish = r; }));
    deleteBff.mockResolvedValue({ ok: true });
    const { rerender } = render(<LikeButton account={1} key="list" kind="post" item={post} />);
    fireEvent.click(screen.getByRole('button'));
    rerender(<LikeButton account={1} key="detail" kind="post" item={{ ...post }} />);
    fireEvent.click(screen.getByRole('button', { name: '좋아요 3개' }));
    expect(deleteBff).not.toHaveBeenCalled();
    finish({ ok: true });
    await waitFor(() => expect(deleteBff).toHaveBeenCalledOnce());
  });

  it.each([
    ['post' as const, post, '/api/bff/feed/posts/3', { likedByMe: true }],
    ['comment' as const, { ...post, postId: 8 }, '/api/bff/feed/posts/8/comments?cursor=2&size=1', { items: [{ id: 3, likedByMe: true }], nextCursor: null }],
  ])('%s: 응답만 잃었으면 서버에서 확인해 그대로 둔다', async (kind, target, path, data) => {
    postBff.mockResolvedValue({ ok: false, message: '서버에 연결할 수 없습니다.' });
    getBff.mockResolvedValue({ ok: true, status: 200, data });
    render(<LikeButton account={1} kind={kind} item={target} />);
    fireEvent.click(screen.getByRole('button'));
    await waitFor(() => expect(likeStore.get(kind, 3)?.sending).toBe(false));
    expect(getBff).toHaveBeenCalledWith(path, 1);
    expect(screen.getByRole('button', { name: '좋아요 3개' })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });
});
