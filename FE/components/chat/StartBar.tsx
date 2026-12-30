'use client';

import { useRef } from 'react';
import Link from 'next/link';
import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import { TITLE_MAX_LENGTH } from '@/lib/chat/logic';
import type { MemberHit } from '@/lib/chat/types';
import { useBottomBar } from '@/lib/useBottomBar';

type StartBarProps = {
  picked: MemberHit[];
  asGroup: boolean;
  title: string;
  starting: boolean;
  error: string | null;
  /** 그룹이 이미 만들어졌을 수 있다. 목록에서 확인하는 길을 함께 보인다. */
  maybeCreated: boolean;
  onRemove: (id: number) => void;
  onTitle: (title: string) => void;
  onAsGroup: (asGroup: boolean) => void;
  onStart: () => void;
  /** 마지막 사람까지 빼서 이 칸이 사라질 때 초점을 받을 곳을 정한다. */
  onEmptied: () => void;
};

/** 고른 사람과 시작 단추. 화면 아래에 붙여 두어 사람을 골라도 검색 결과의 자리가 움직이지 않는다. */
export function StartBar({ picked, asGroup, title, starting, error, maybeCreated, onRemove, onTitle, onAsGroup, onStart, onEmptied }: StartBarProps) {
  const formRef = useRef<HTMLFormElement | null>(null);
  const chipsRef = useRef<HTMLUListElement | null>(null);
  useBottomBar(formRef);

  function remove(index: number) {
    const chips = chipsRef.current!.querySelectorAll('button');
    const next = chips[index + 1] ?? chips[index - 1];
    if (next) next.focus();
    else onEmptied();
    onRemove(picked[index].id);
  }

  return (
    <form ref={formRef} aria-label="대화 시작" data-bottom-bar onSubmit={(event) => { event.preventDefault(); onStart(); }}
      className="sticky bottom-[calc(3.5rem+1px+env(safe-area-inset-bottom))] z-10 border-t border-line bg-paper py-3 md:bottom-0">
      {error && <p role="alert" className="pb-2 text-sm text-danger">{error}</p>}
      {maybeCreated && <Link href="/chat" className="mb-2 inline-flex min-h-11 items-center text-sm font-semibold text-brand">채팅 목록에서 확인하기</Link>}
      <fieldset disabled={starting} className="flex min-w-0 flex-col gap-3">
        <ul ref={chipsRef} aria-label="고른 사람" className="flex max-h-24 flex-wrap gap-2 overflow-y-auto">
          {picked.map((member, index) => (
            <li key={member.id}>
              <button type="button" aria-label={`${member.nickname} 빼기`} onClick={() => remove(index)}
                className="inline-flex min-h-11 items-center gap-1.5 rounded-full bg-surface-muted px-3.5 text-sm">
                {member.nickname}<span aria-hidden="true" className="text-ink-muted">✕</span>
              </button>
            </li>
          ))}
        </ul>
        {asGroup && (
          <Field label="그룹 이름" optional>
            <input value={title} maxLength={TITLE_MAX_LENGTH} onChange={(event) => onTitle(event.target.value)}
              placeholder="비우면 참여자 이름으로 보입니다" className={INPUT_CLASS} />
          </Field>
        )}
        <div className="flex gap-2">
          {picked.length === 1 && (
            <Button type="button" variant="secondary" onClick={() => onAsGroup(!asGroup)} className="min-h-12 flex-1">
              {asGroup ? '1:1 대화로 바꾸기' : '그룹으로 만들기'}
            </Button>
          )}
          <Button type="submit" loading={starting} className="min-h-12 flex-1 text-base">
            {starting ? '여는 중' : maybeCreated ? '그래도 다시 만들기' : asGroup ? '그룹 만들기' : '대화 시작'}
          </Button>
        </div>
      </fieldset>
    </form>
  );
}
