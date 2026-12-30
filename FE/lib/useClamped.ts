'use client';

import { useEffect, useState, type RefObject } from 'react';

/** 줄 수를 제한한 글이 실제로 잘렸는지. 화면 너비가 바뀌거나 글꼴이 늦게 와도 다시 잰다. */
export function useClamped(ref: RefObject<HTMLElement | null>): boolean {
  const [clamped, setClamped] = useState(false);

  useEffect(() => {
    const element = ref.current;
    if (!element) return;
    let left = false;
    const measure = () => { if (!left) setClamped(element.scrollHeight > element.clientHeight + 1); };
    const observer = new ResizeObserver(measure); // 붙이는 순간에도 한 번 부른다
    observer.observe(element);
    void document.fonts?.ready.then(measure);
    return () => { left = true; observer.disconnect(); };
  }, [ref]);

  return clamped;
}
