'use client';

import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { NAV_ITEMS, isActive, shouldShowTabBar } from '@/lib/layout/header';

/** 탭 아이콘. 24x24 선 그림이며 글자가 뜻을 전하므로 화면 읽기에서는 뺀다. */
const ICON_PATHS: Record<(typeof NAV_ITEMS)[number]['href'], string> = {
  '/': 'M4 11l8-7 8 7v9h-5v-6H9v6H4z',
  '/feed': 'M5 4h14v16H5zM8.500 9h7M8.500 13h7M8.500 17h4',
  '/performances': 'M4 6h16v14H4zM4 10h16M8 3.500V8M16 3.500V8',
  '/recruitments': 'M12.500 8a3.500 3.500 0 11-7 0 3.500 3.500 0 017 0zM3 20c0-4 2.500-6 6-6s6 2 6 6M18.500 8v6M15.500 11h6',
  '/chat': 'M12 4c5 0 9 3.200 9 7.300s-4 7.200-9 7.200c-1 0-2-.1-2.900-.4L5 20.500l.9-3.700C4.100 15.500 3 13.500 3 11.300 3 7.200 7 4 12 4z',
};

/**
 * 모바일 하단 탭. PC에서는 헤더의 메뉴를 쓴다.
 * 화면에 겹쳐 띄우지 않고 문서 끝에 붙는 sticky라서, 화면마다 아래 여백을 따로 줄 필요가 없다.
 */
export function TabBar() {
  const pathname = usePathname();
  if (!shouldShowTabBar(pathname)) return null;

  return (
    <nav aria-label="하단 메뉴" className="sticky bottom-0 z-20 mt-auto border-t border-line bg-paper pb-[env(safe-area-inset-bottom)] md:hidden">
      <ul className="grid grid-cols-5">
        {NAV_ITEMS.map((item) => {
          const active = isActive(pathname, item.href);
          return (
            <li key={item.href}>
              <Link
                href={item.href}
                aria-current={active ? 'page' : undefined}
                className={`flex h-14 flex-col items-center justify-center gap-0.5 text-xs focus-visible:-outline-offset-2 ${active ? 'font-bold text-ink' : 'text-ink-faint'}`}
              >
                <svg aria-hidden="true" viewBox="0 0 24 24" className="size-6" fill="none" stroke="currentColor"
                  strokeWidth={active ? 2.3 : 1.7} strokeLinecap="round" strokeLinejoin="round">
                  <path d={ICON_PATHS[item.href]} />
                </svg>
                {item.label}
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
