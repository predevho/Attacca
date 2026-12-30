'use client';

import { useEffect, useRef } from 'react';
import { neighborsOf, saveListReturn, takeListReturn, type ListReturn } from '@/lib/navigation/listReturn';

/** 다시 읽을 최대 항목 수(20개씩 10쪽). */
const MAX_ITEMS = 200;
/** 그사이 새 글이 올라와 뒤로 밀렸을 수 있어 한 쪽을 더 찾는다. */
const EXTRA_ITEMS = 20;
const SCROLL_KEYS = new Set(['ArrowUp', 'ArrowDown', 'PageUp', 'PageDown', 'Home', 'End']);

type ListState = {
  items: { id: number }[];
  loaded: boolean;
  isLoading: boolean;
  error: string | null;
  hasMore: boolean;
  /** 다음 쪽을 읽는다. 읽는 중이면 아무것도 하지 않아 자동 불러오기와 겹치지 않는다. */
  retry: () => void;
};

/**
 * 목록에서 항목을 열고 돌아오면 그 항목을 같은 높이에 놓는다.
 * 돌려주는 `remember`를 항목 링크를 누를 때 부르고, 각 줄에는 `data-item-id`를 붙인다.
 */
export function useListReturn(href: string, { items, loaded, isLoading, error, hasMore, retry }: ListState) {
  const target = useRef<ListReturn | null>(null);

  useEffect(() => {
    target.current = takeListReturn(href);
    if (!target.current) return;
    // 사용자가 직접 움직이면 그만둔다. scroll은 브라우저의 자동 복원으로도 나서 근거가 되지 않는다.
    const cancel = () => { target.current = null; };
    // "다시 시도"를 누르는 것은 움직이는 것이 아니다. 단추를 누르는 스페이스와 스크롤 막대 밖의 클릭은 뺀다.
    const onKey = (event: KeyboardEvent) => {
      const onControl = event.target instanceof Element && event.target.closest('a, button, input, select, textarea');
      if (SCROLL_KEYS.has(event.key) || (event.key === ' ' && !onControl)) cancel();
    };
    const onPointer = (event: PointerEvent) => { if (event.clientX >= document.documentElement.clientWidth) cancel(); };
    window.addEventListener('wheel', cancel, { passive: true });
    window.addEventListener('touchmove', cancel, { passive: true });
    window.addEventListener('pointerdown', onPointer);
    window.addEventListener('keydown', onKey);
    return () => {
      window.removeEventListener('wheel', cancel);
      window.removeEventListener('touchmove', cancel);
      window.removeEventListener('pointerdown', onPointer);
      window.removeEventListener('keydown', onKey);
    };
    // 조건이 바뀌면 목록이 새로 만들어지므로 처음 한 번만 읽는다.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    const record = target.current;
    // 한 쪽을 못 읽었으면 기다린다. 사용자가 다시 시도하면 이어서 찾는다.
    if (!record || !loaded || isLoading || error) return;

    const ids = new Set(items.map((item) => item.id));
    const limit = Math.min(record.count + EXTRA_ITEMS, MAX_ITEMS);
    if (!ids.has(record.id) && hasMore && items.length < limit) { retry(); return; }

    target.current = null;
    const id = [record.id, ...record.neighbors].find((candidate) => ids.has(candidate));
    const row = id === undefined ? null : document.querySelector(`[data-item-id="${id}"]`);
    if (row) window.scrollBy({ top: row.getBoundingClientRect().top - record.top, behavior: 'instant' });
  }, [items, loaded, isLoading, error, hasMore, retry]);

  return function remember(id: number) {
    const row = document.querySelector(`[data-item-id="${id}"]`);
    if (!row) return;
    saveListReturn({ href, id, top: row.getBoundingClientRect().top, neighbors: neighborsOf(items.map((item) => item.id), id), count: items.length });
  };
}
