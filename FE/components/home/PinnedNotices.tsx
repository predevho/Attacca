'use client';

import { useId, useState } from 'react';
import Link from 'next/link';
import type { PublicNotice } from '@/lib/home/types';

/** 고정 공지. 첫 공지만 한 줄로 보이고 나머지는 펼친다. 공연 소식과 섞지 않는다. */
export function PinnedNotices({ notices }: { notices: PublicNotice[] }) {
  const id = useId();
  const [open, setOpen] = useState(false);
  if (notices.length === 0) return null;
  const [first, ...rest] = notices;

  return (
    <section aria-label="공지" className="mt-3 rounded-lg bg-surface-muted px-4">
      <div className="flex items-center gap-3">
        <span aria-hidden="true" className="shrink-0 text-sm font-semibold text-brand">공지</span>
        <NoticeLink notice={first} />
        {rest.length > 0 && (
          <button type="button" aria-expanded={open} aria-controls={id} onClick={() => setOpen(!open)} className="min-h-11 shrink-0 text-sm text-ink-muted">
            {open ? '접기' : `${rest.length}건 더`}
          </button>
        )}
      </div>
      <ul id={id} hidden={!open} className="border-t border-line pb-1">
        {rest.map((notice) => <li key={notice.id} className="flex"><NoticeLink notice={notice} /></li>)}
      </ul>
    </section>
  );
}

function NoticeLink({ notice }: { notice: PublicNotice }) {
  return (
    <Link href={`/notices/${notice.id}`} className="flex min-h-11 min-w-0 flex-1 items-center text-sm">
      <span className="truncate">{notice.title}</span>
    </Link>
  );
}
