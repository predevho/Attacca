'use client';

import { useEffect, type RefObject } from 'react';

/**
 * 화면 아래에 붙은 칸의 실제 높이를 --bottom-bar로 알린다. Tab으로 옮긴 초점이 그 뒤에 숨지 않게 한다.
 * 칸에는 data-bottom-bar를 함께 붙인다. (globals.css의 scroll-padding-bottom)
 */
export function useBottomBar(ref: RefObject<HTMLElement | null>) {
  useEffect(() => {
    const bar = ref.current;
    if (!bar) return;
    const root = document.documentElement.style;
    const observer = new ResizeObserver(() => root.setProperty('--bottom-bar', `${bar.offsetHeight}px`));
    observer.observe(bar);
    return () => { observer.disconnect(); root.removeProperty('--bottom-bar'); };
  }, [ref]);
}
