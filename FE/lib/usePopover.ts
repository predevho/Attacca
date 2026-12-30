'use client';

import { useEffect, useRef, useState } from 'react';

/**
 * 단추를 누르면 펼쳐지는 영역의 여닫기. Esc, 바깥 누르기, 초점이 밖으로 나갈 때 닫는다.
 * 방향키로 움직이는 메뉴(role=menu)가 아니라 링크와 단추가 들어 있는 영역이다.
 */
export function usePopover() {
  const [open, setOpen] = useState(false);
  const rootRef = useRef<HTMLDivElement | null>(null);
  const buttonRef = useRef<HTMLButtonElement | null>(null);

  useEffect(() => {
    if (!open) return;
    function onKeyDown(event: KeyboardEvent) {
      if (event.key !== 'Escape') return;
      setOpen(false);
      buttonRef.current?.focus();
    }
    function onPointerDown(event: PointerEvent) {
      if (!rootRef.current?.contains(event.target as Node)) setOpen(false);
    }
    document.addEventListener('keydown', onKeyDown);
    document.addEventListener('pointerdown', onPointerDown);
    return () => {
      document.removeEventListener('keydown', onKeyDown);
      document.removeEventListener('pointerdown', onPointerDown);
    };
  }, [open]);

  function onBlur(event: React.FocusEvent) {
    // relatedTarget이 없으면 창을 벗어났거나 빈 곳을 누른 것이다. 빈 곳은 pointerdown이 처리한다.
    const next = event.relatedTarget;
    if (next && !event.currentTarget.contains(next)) setOpen(false);
  }

  return { open, setOpen, rootRef, buttonRef, onBlur };
}
