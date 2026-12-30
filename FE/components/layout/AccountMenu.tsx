'use client';

import Link from 'next/link';
import { ThemeOptions } from '@/components/theme/ThemeOptions';
import { VerifiedMark } from '@/components/ui/VerifiedMark';
import { isActive } from '@/lib/layout/header';
import type { Me } from '@/lib/feed/types';
import { usePopover } from '@/lib/usePopover';

const ITEM = 'flex min-h-11 w-full items-center rounded-lg px-3 text-left hover:bg-surface-muted';

/**
 * 오른쪽 위 얼굴 버튼과 계정 메뉴.
 * 방향키로 움직이는 메뉴(role=menu)가 아니라, 링크와 버튼이 들어 있는 펼침 영역이다. Tab으로 차례로 이동한다.
 */
export function AccountMenu({ me, pathname, onLogout }: { me: Me; pathname: string; onLogout: () => void }) {
  const { open, setOpen, rootRef, buttonRef, onBlur } = usePopover();

  const link = (href: string, label: string) => (
    <Link href={href} aria-current={isActive(pathname, href) ? 'page' : undefined} onClick={() => setOpen(false)} className={ITEM}>
      {label}
    </Link>
  );

  return (
    <div
      ref={rootRef}
      className="relative"
      onBlur={onBlur}
    >
      <button
        ref={buttonRef}
        type="button"
        aria-label={`${me.nickname} 계정 메뉴`}
        aria-expanded={open}
        aria-controls="account-menu"
        onClick={() => setOpen((value) => !value)}
        className="grid size-11 place-items-center rounded-full"
      >
        <span aria-hidden="true" className="grid size-8 place-items-center rounded-full bg-surface-muted text-xs font-semibold text-ink-muted">
          {[...me.nickname].slice(0, 2).join('')}
        </span>
      </button>

      <div id="account-menu" hidden={!open}
        className="absolute right-0 top-full z-30 w-64 rounded-xl border border-line bg-paper p-2 text-sm text-ink shadow-lg">
        <p className="flex items-center gap-1 px-3 py-2 font-semibold">
          <span className="truncate">{me.nickname}</span>
          {me.verified && <VerifiedMark />}
        </p>
        {link('/profile', '내 프로필')}
        {link('/recruitments/applications/me', '내 지원 현황')}
        {me.role === 'ADMIN' && link('/admin', '관리')}
        <div className="px-1 py-2"><ThemeOptions /></div>
        <button type="button" onClick={onLogout} className={`${ITEM} text-ink-muted`}>로그아웃</button>
      </div>
    </div>
  );
}
