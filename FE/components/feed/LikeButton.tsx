'use client';

import { useSyncExternalStore } from 'react';
import { likeStore, shownLike, type LikeKind } from '@/lib/feed/likeStore';
import type { Likeable } from '@/lib/feed/types';

type LikeButtonProps = {
  kind: LikeKind;
  item: Likeable;
  /** 이 화면의 회원. 아직 모르면 누를 수 없다. */
  account: number | undefined;
};

export function LikeButton({ kind, item, account }: LikeButtonProps) {
  const entry = useSyncExternalStore(likeStore.subscribe, () => likeStore.get(kind, item.id), () => undefined);
  const { liked, count, failed } = shownLike(item, entry);
  return (
    <>
      <button
        type="button"
        disabled={account === undefined}
        onClick={() => { if (account !== undefined) likeStore.toggle(kind, item, account); }}
        // 눌림 여부는 aria-pressed가 전하므로 이름에는 넣지 않는다.
        aria-label={`좋아요 ${count}개`}
        aria-pressed={liked}
        className={`inline-flex min-h-11 min-w-11 items-center gap-1.5 rounded-lg px-2 text-[13px] tabular-nums ${liked ? 'font-semibold text-danger' : 'text-ink-muted'}`}
      >
        <svg aria-hidden="true" viewBox="0 0 24 24" className="size-5" fill={liked ? 'currentColor' : 'none'} stroke="currentColor" strokeWidth="1.7" strokeLinejoin="round">
          <path d="M12 20S4 15 4 9.5A4.3 4.3 0 0112 7a4.3 4.3 0 018 2.5C20 15 12 20 12 20z" />
        </svg>
        <span aria-hidden="true">{count}</span>
      </button>
      {failed && <span role="alert" className="text-[13px] text-danger">반영하지 못했습니다. 다시 눌러 주세요.</span>}
    </>
  );
}
