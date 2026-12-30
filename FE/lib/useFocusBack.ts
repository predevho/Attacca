'use client';

import { useEffect, useRef } from 'react';

/** 펼쳤던 영역이 닫히면 그것을 연 버튼으로 초점을 돌려준다. 버튼에 돌려준 ref를 붙인다. */
export function useFocusBack(open: boolean) {
  const buttonRef = useRef<HTMLButtonElement | null>(null);
  const wasOpen = useRef(false);
  useEffect(() => {
    if (wasOpen.current && !open) buttonRef.current?.focus();
    wasOpen.current = open;
  }, [open]);
  return buttonRef;
}
