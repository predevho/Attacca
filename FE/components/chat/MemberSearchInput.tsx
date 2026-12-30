'use client';

import { useEffect, useState } from 'react';
import { AuthorBadge } from '@/components/feed/AuthorBadge';
import { Avatar } from '@/components/ui/Avatar';
import { INPUT_CLASS } from '@/components/ui/Field';
import { getBff } from '@/lib/api';
import { MIN_SEARCH_LENGTH, searchUrl } from '@/lib/chat/logic';
import type { MemberHit } from '@/lib/chat/types';

/** 타이핑이 멈췄다고 볼 시간. 글자마다 요청을 보내지 않기 위한 값. */
const DEBOUNCE_MS = 300;

type MemberSearchInputProps = {
  disabled?: boolean;
  /** 결과를 누를 때마다 부른다. 이미 고른 사람을 다시 누르면 빼는 처리는 부르는 쪽이 한다. */
  onPick: (member: MemberHit) => void;
  /** 고른 사람을 결과에 표시한다. 주지 않으면 누르는 즉시 실행되는 단추로 본다. */
  pickedIds?: number[];
  /** 이미 방에 있어 고를 수 없는 사람. */
  joinedIds?: number[];
};

/** 닉네임으로 회원을 찾아 고르는 입력. 새 대화와 그룹 초대가 같이 쓴다. (DOMAIN-MEMBER-STATUTE §3.2.1) */
export function MemberSearchInput({ disabled, onPick, pickedIds, joinedIds = [] }: MemberSearchInputProps) {
  const [query, setQuery] = useState('');
  const [attempt, setAttempt] = useState(0);
  // 어떤 검색어의 결과인지 함께 둔다. hits가 null이면 찾지 못한 것이 아니라 검색에 실패한 것이다.
  const [result, setResult] = useState<{ q: string; hits: MemberHit[] | null } | null>(null);

  const q = query.trim();
  const tooShort = q.length < MIN_SEARCH_LENGTH;
  const current = !tooShort && result?.q === q ? result : null;
  const hits = current?.hits ?? [];

  useEffect(() => {
    if (q.length < MIN_SEARCH_LENGTH) return;
    let cancelled = false;
    const timer = setTimeout(async () => {
      const r = await getBff<MemberHit[]>(searchUrl(q));
      if (!cancelled) setResult({ q, hits: r.ok && r.data ? r.data : null });
    }, DEBOUNCE_MS);
    return () => { cancelled = true; clearTimeout(timer); };
  }, [q, attempt]);

  function status(): string {
    if (tooShort) return q ? '두 글자 이상 입력해 주세요.' : '';
    if (!current) return '찾는 중…';
    if (!current.hits) return '';
    return hits.length > 0 ? `${hits.length}명을 찾았습니다.` : `‘${q}’ 회원을 찾지 못했습니다.`;
  }

  return (
    <div>
      <input type="search" aria-label="닉네임으로 회원 찾기" placeholder="닉네임으로 찾기" autoComplete="off" enterKeyHint="search"
        value={query} onChange={(event) => setQuery(event.target.value)} className={INPUT_CLASS} />
      <p role="status" className="min-h-5 py-2 text-sm text-ink-muted">{status()}</p>

      {current && !current.hits && (
        <div role="alert" className="flex items-center gap-3 text-sm text-danger">
          검색하지 못했습니다.
          <button type="button" onClick={() => { setResult(null); setAttempt((n) => n + 1); }}
            className="min-h-11 rounded-lg px-2 font-semibold text-brand">다시 시도</button>
        </div>
      )}

      {hits.length > 0 && (
        <ul aria-label="검색 결과">
          {hits.map((member) => {
            const picked = pickedIds?.includes(member.id);
            const joined = joinedIds.includes(member.id);
            return (
              <li key={member.id}>
                <button type="button" disabled={disabled || joined} aria-pressed={picked} onClick={() => onPick(member)}
                  className="-mx-2 flex min-h-14 w-[calc(100%+1rem)] items-center gap-3 rounded-lg px-2 text-left hover:bg-surface-muted disabled:opacity-50">
                  <Avatar member={member} />
                  <span className="min-w-0 flex-1 break-all"><AuthorBadge author={member} /></span>
                  {joined && <span className="shrink-0 text-sm text-ink-muted">참여 중</span>}
                  {/* 선택 여부는 aria-pressed가 읽어 준다. */}
                  {picked && <span aria-hidden="true" className="shrink-0 text-sm font-semibold text-brand">✓ 선택됨</span>}
                </button>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
