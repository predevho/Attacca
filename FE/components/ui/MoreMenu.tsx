'use client';

import { useId, type RefObject } from 'react';
import { usePopover } from '@/lib/usePopover';

export type MenuItem = { label: string; onSelect: () => void; danger?: boolean };

type MoreMenuProps = {
  /** 점 세 개 단추의 이름. */
  label: string;
  items: MenuItem[];
  disabled?: boolean;
  /** 고른 일이 끝난 뒤 초점을 돌려줄 때 쓴다. */
  buttonRef?: RefObject<HTMLButtonElement | null>;
};

/** 자주 쓰지 않는 일을 모아 둔 점 세 개 메뉴. */
export function MoreMenu({ label, items, disabled = false, buttonRef: outerRef }: MoreMenuProps) {
  const id = useId();
  const { open, setOpen, rootRef, buttonRef, onBlur } = usePopover();
  const choose = (action: () => void) => () => { setOpen(false); buttonRef.current?.focus(); action(); };

  return (
    <div ref={rootRef} onBlur={onBlur} className="relative">
      <button
        ref={(element) => { buttonRef.current = element; if (outerRef) outerRef.current = element; }}
        type="button" aria-label={label} aria-expanded={open} aria-controls={id} disabled={disabled}
        onClick={() => setOpen(!open)}
        className="grid size-11 place-items-center rounded-full text-ink-muted disabled:opacity-50"
      >
        <svg aria-hidden="true" viewBox="0 0 24 24" className="size-5" fill="currentColor"><circle cx="5" cy="12" r="1.8" /><circle cx="12" cy="12" r="1.8" /><circle cx="19" cy="12" r="1.8" /></svg>
      </button>
      <div id={id} hidden={!open} className="absolute right-0 top-full z-20 w-36 rounded-xl border border-line bg-paper p-2 text-sm text-ink shadow-lg">
        {items.map((item) => (
          <button key={item.label} type="button" onClick={choose(item.onSelect)}
            className={`flex min-h-11 w-full items-center rounded-lg px-3 text-left hover:bg-surface-muted ${item.danger ? 'text-danger' : ''}`}>
            {item.label}
          </button>
        ))}
      </div>
    </div>
  );
}
