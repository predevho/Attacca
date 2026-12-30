import { deleteBff, getBff, postBff } from '@/lib/api';
import type { Comment, CursorPage, Likeable, Post } from '@/lib/feed/types';

export type LikeKind = 'post' | 'comment';
/** unknown은 응답을 받지 못했거나 서버 오류다. 서버에는 반영됐을 수도 있다. */
export type SendResult = 'ok' | 'rejected' | 'unknown';

export type LikeApi = {
  /** `account`는 단추를 누른 화면의 회원이다. 지금 로그인한 회원이 다르면 서버가 거절한다. */
  send: (kind: LikeKind, item: Likeable, liked: boolean, account: number) => Promise<SendResult>;
  /** 서버의 지금 상태. 알 수 없으면 null. */
  read: (kind: LikeKind, item: Likeable, account: number) => Promise<boolean | null>;
};

export type LikeEntry = {
  /** 사용자가 마지막으로 고른 상태. 화면은 이 값을 보여준다. */
  wanted: boolean;
  /** 서버가 마지막으로 받아들인 상태. 실패하면 여기로 되돌린다. */
  confirmed: boolean;
  sending: boolean;
  failed: boolean;
};

/**
 * 좋아요를 항목마다 한 번에 하나씩 보낸다.
 * 누를 때마다 바로 보내면 요청이 뒤바뀌어 도착해 화면과 서버가 달라질 수 있다.
 * 보내는 사이 마음이 바뀌면 앞의 요청이 끝난 뒤 마지막 상태만 보낸다.
 */
export function createLikeStore({ send, read }: LikeApi) {
  const entries = new Map<string, LikeEntry>();
  const settledAt = new Map<string, number>();
  const listeners = new Set<() => void>();
  let clock = 0;
  let owner: number | null = null;
  let session = 0;
  const keyOf = (kind: LikeKind, id: number) => `${kind}:${id}`;
  const notify = () => listeners.forEach((listener) => listener());

  function set(key: string, entry: LikeEntry) {
    entries.set(key, entry);
    notify();
  }

  function clear() {
    session += 1;
    owner = null;
    entries.clear();
    settledAt.clear();
    notify();
  }

  function belongsTo(memberId: number) {
    if (owner !== null && owner !== memberId) clear();
    owner = memberId;
  }

  async function run(kind: LikeKind, item: Likeable, account: number) {
    const key = keyOf(kind, item.id);
    const startedIn = session;
    let doubtful = false; // 서버가 어느 상태인지 모른다
    for (;;) {
      const target = entries.get(key)!.wanted;
      const result = await send(kind, item, target, account);
      if (session !== startedIn) return; // 로그아웃했거나 계정이 바뀌었다. 남은 선택을 새 계정으로 보내지 않는다.
      if (result === 'ok') {
        doubtful = false;
        set(key, { ...entries.get(key)!, confirmed: target });
      } else if (result === 'unknown') {
        doubtful = true;
      }
      if (entries.get(key)!.wanted !== target) continue; // 그사이 바뀐 마지막 선택을 보내면 서버와 맞는다

      if (doubtful) {
        const actual = await read(kind, item, account);
        if (session !== startedIn) return;
        if (actual !== null) set(key, { ...entries.get(key)!, confirmed: actual });
        if (entries.get(key)!.wanted !== target) continue;
      }
      const { confirmed } = entries.get(key)!;
      settledAt.set(key, ++clock);
      set(key, { wanted: confirmed, confirmed, sending: false, failed: confirmed !== target });
      return;
    }
  }

  return {
    subscribe(listener: () => void) {
      listeners.add(listener);
      return () => { listeners.delete(listener); };
    },
    get: (kind: LikeKind, id: number) => entries.get(keyOf(kind, id)),

    /** `item`의 상태는 서버에서 받은 처음 값이다. 이미 누른 적이 있으면 쓰지 않는다. */
    toggle(kind: LikeKind, item: Likeable, account: number) {
      belongsTo(account);
      const key = keyOf(kind, item.id);
      const entry = entries.get(key) ?? { wanted: item.likedByMe, confirmed: item.likedByMe, sending: false, failed: false };
      set(key, { ...entry, wanted: !entry.wanted, sending: true, failed: false });
      if (!entry.sending) void run(kind, item, account);
    },

    /** 서버에서 다시 읽기 전에 부른다. 돌려준 값을 읽은 뒤 `refreshed`에 넘긴다. */
    mark: () => clock,
    /** 새로 읽은 값이 더 정확하므로, 읽기 시작하기 전에 끝난 좋아요 기록은 버린다. */
    refreshed(kind: LikeKind, ids: number[], since: number) {
      for (const id of ids) {
        const key = keyOf(kind, id);
        const entry = entries.get(key);
        if (entry && !entry.sending && settledAt.get(key)! <= since) { entries.delete(key); settledAt.delete(key); }
      }
      notify();
    },

    /** 지금 로그인한 회원을 알린다. 다른 회원이면 앞 회원의 기록과 보내려던 선택을 버린다. */
    belongsTo,
    clear,
  };
}

/** 화면에 보일 좋아요. 받은 숫자에 내가 바꾼 만큼만 더하거나 뺀다. */
export function shownLike(item: { likedByMe: boolean; likeCount: number }, entry: LikeEntry | undefined) {
  const liked = entry?.wanted ?? item.likedByMe;
  return { liked, count: Math.max(0, item.likeCount + Number(liked) - Number(item.likedByMe)), failed: entry?.failed ?? false };
}

const api: LikeApi = {
  async send(kind, item, liked, account) {
    const path = `/api/bff/feed/${kind}s/${item.id}/like`;
    const r = liked ? await postBff(path, undefined, account) : await deleteBff(path, account);
    if (r.ok) return 'ok';
    // 2xx인데 실패로 온 것은 처리된 뒤 응답 내용만 깨진 것일 수 있다.
    return r.status === undefined || r.status >= 500 || r.status < 300 ? 'unknown' : 'rejected';
  },
  async read(kind, item, account) {
    if (kind === 'post') return (await getBff<Post>(`/api/bff/feed/posts/${item.id}`, account)).data?.likedByMe ?? null;
    // 댓글 하나만 읽는 주소가 없다. 바로 앞 번호 다음부터 한 개를 읽으면 그 댓글이 온다.
    const r = await getBff<CursorPage<Comment>>(`/api/bff/feed/posts/${item.postId}/comments?cursor=${item.id - 1}&size=1`, account);
    return r.data?.items.find((comment) => comment.id === item.id)?.likedByMe ?? null;
  },
};

/**
 * 앱 전체에서 하나만 쓴다. 피드를 나갔다 들어오거나 목록에서 누르고 곧바로 상세를 열어도 보내는 순서가 이어진다.
 * 누른 뒤에만 채워지므로 서버에서 그릴 때는 늘 비어 있다.
 */
export const likeStore = createLikeStore(api);
