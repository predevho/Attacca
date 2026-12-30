import { act, fireEvent, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cameFrom, neighborsOf, saveListReturn, takeListReturn } from '@/lib/navigation/listReturn';
import { useListReturn } from '@/lib/navigation/useListReturn';

const HREF = '/recruitments?part=CELLO';
const record = { href: HREF, id: 25, top: 300, neighbors: [26, 24], count: 40 };
const range = (from: number, to: number) => Array.from({ length: to - from + 1 }, (_, i) => ({ id: from + i }));

function setNavigation(value: unknown) { Object.defineProperty(window, 'navigation', { value, configurable: true }); }
const at = (key: string) => setNavigation({ currentEntry: { key, url: null, index: 0 }, entries: () => [] });

const scrollBy = vi.fn();
/** 줄을 화면 위에서 top만큼 떨어진 곳에 그린다. */
function draw(id: number, top: number) {
  const row = document.createElement('li');
  row.dataset.itemId = String(id);
  row.getBoundingClientRect = () => ({ top }) as DOMRect;
  document.body.append(row);
}

beforeEach(() => { sessionStorage.clear(); scrollBy.mockReset(); vi.stubGlobal('scrollBy', scrollBy); at('list'); });
afterEach(() => { document.body.innerHTML = ''; vi.unstubAllGlobals(); vi.useRealTimers(); setNavigation(undefined); });

describe('돌아올 위치 기록', () => {
  it('같은 방문 기록 칸과 같은 조건에서만, 한 번만 꺼내 쓴다', () => {
    saveListReturn(record);
    at('other');
    expect(takeListReturn(HREF)).toBeNull();
    at('list');
    expect(takeListReturn(HREF)).toMatchObject(record);
    expect(takeListReturn(HREF)).toBeNull();
    saveListReturn(record);
    expect(takeListReturn('/recruitments')).toBeNull();
  });

  it('30분이 지난 기록은 쓰지 않는다', () => {
    vi.useFakeTimers();
    saveListReturn(record);
    vi.advanceTimersByTime(30 * 60 * 1000);
    expect(takeListReturn(HREF)).toBeNull();
  });

  it('Navigation API가 없거나 저장소가 막혀 있어도 오류를 내지 않는다', () => {
    setNavigation(undefined);
    expect(() => saveListReturn(record)).not.toThrow();
    expect(takeListReturn(HREF)).toBeNull();
    expect(cameFrom('/recruitments')).toBe(false);
    at('list');
    vi.stubGlobal('sessionStorage', { setItem() { throw new Error('막힘'); }, getItem() { throw new Error('막힘'); } });
    expect(() => saveListReturn(record)).not.toThrow();
    expect(takeListReturn(HREF)).toBeNull();
  });

  it('이웃은 가까운 순서로, 목록 끝에서는 있는 것만 고른다', () => {
    expect(neighborsOf([1, 2, 3, 4, 5], 3)).toEqual([4, 2, 5, 1]);
    expect(neighborsOf([1, 2], 2)).toEqual([1]);
  });

  it('바로 앞 화면이 그 목록일 때만 뒤로 갈 수 있다고 본다', () => {
    const entries = ['http://x/recruitments?part=CELLO', 'http://x/recruitments/7', 'http://x/recruitments/7/edit'].map((url, index) => ({ key: url, url, index }));
    const stand = (index: number) => setNavigation({ currentEntry: entries[index], entries: () => entries });
    stand(1); expect(cameFrom('/recruitments')).toBe(true);
    stand(2); expect(cameFrom('/recruitments')).toBe(false);
    stand(0); expect(cameFrom('/recruitments')).toBe(false);
  });
});

describe('useListReturn', () => {
  const retry = vi.fn();
  const state = (items: { id: number }[], over = {}) => ({ items, loaded: true, isLoading: false, error: null as string | null, hasMore: true, retry, ...over });
  const start = (first: ReturnType<typeof state>) => renderHook((s) => useListReturn(HREF, s), { initialProps: first });
  beforeEach(() => { retry.mockReset(); });

  it('누른 줄이 나올 때까지 이어서 읽고, 나오면 같은 높이에 한 번만 놓는다', () => {
    saveListReturn(record);
    const { rerender } = start(state([], { loaded: false, isLoading: true }));
    rerender(state(range(1, 20)));
    expect(retry).toHaveBeenCalledTimes(1);
    expect(scrollBy).not.toHaveBeenCalled();
    draw(25, 1500);
    rerender(state(range(1, 40)));
    expect(scrollBy).toHaveBeenCalledWith({ top: 1200, behavior: 'instant' });
    rerender(state(range(1, 60)));
    expect(scrollBy).toHaveBeenCalledTimes(1);
    expect(retry).toHaveBeenCalledTimes(1);
  });

  it('누른 공고가 사라졌으면 한 쪽만 더 찾아보고 이웃에 맞춘다', () => {
    saveListReturn(record);
    const without = (to: number) => range(1, to + 1).filter(({ id }) => id !== 25);
    draw(26, 900);
    const { rerender } = start(state(without(40)));
    expect(retry).toHaveBeenCalledTimes(1);
    rerender(state(without(60)));
    expect(retry).toHaveBeenCalledTimes(1);
    expect(scrollBy).toHaveBeenCalledWith({ top: 600, behavior: 'instant' });
  });

  it('중간에 실패하면 혼자 되풀이하지 않고, 다시 읽히면 이어서 찾는다', () => {
    saveListReturn(record);
    const { rerender } = start(state(range(1, 20), { error: '실패' }));
    expect(retry).not.toHaveBeenCalled();
    draw(25, 700);
    rerender(state(range(1, 40)));
    expect(scrollBy).toHaveBeenCalledTimes(1);
  });

  it.each([
    ['휠', () => fireEvent.wheel(window)],
    ['손가락', () => fireEvent.touchMove(window)],
    ['스크롤 막대', () => fireEvent.pointerDown(window, { clientX: document.documentElement.clientWidth })],
    ['키보드', () => fireEvent.keyDown(window, { key: 'PageDown' })],
  ])('%s로 직접 움직이면 더 읽지도 옮기지도 않는다', (_name, move) => {
    saveListReturn(record);
    draw(25, 700);
    const { rerender } = start(state([], { loaded: false, isLoading: true }));
    act(() => { move(); });
    rerender(state(range(1, 20)));
    rerender(state(range(1, 40)));
    expect(retry).not.toHaveBeenCalled();
    expect(scrollBy).not.toHaveBeenCalled();
  });

  it('기록이 없으면 아무것도 하지 않는다', () => {
    start(state(range(1, 20)));
    expect(retry).not.toHaveBeenCalled();
    expect(scrollBy).not.toHaveBeenCalled();
  });

  it('remember는 누른 줄의 높이와 이웃을 남긴다', () => {
    draw(3, 220);
    const { result } = start(state(range(1, 5)));
    result.current(3);
    expect(takeListReturn(HREF)).toMatchObject({ id: 3, top: 220, neighbors: [4, 2, 5, 1], count: 5 });
  });

  it('실패한 뒤 "다시 시도"를 눌러도 이어서 찾는다', () => {
    saveListReturn(record);
    // jsdom의 clientWidth는 0이라 어디를 눌러도 막대로 보인다. 실제 화면 너비를 흉내 낸다.
    const width = vi.spyOn(document.documentElement, 'clientWidth', 'get').mockReturnValue(390);
    const button = document.body.appendChild(document.createElement('button'));
    draw(25, 700);
    const { rerender } = start(state([], { loaded: false, error: '실패' }));
    fireEvent.keyDown(button, { key: 'Tab' });
    fireEvent.keyDown(button, { key: ' ' });
    fireEvent.pointerDown(button, { clientX: 100 });
    rerender(state(range(1, 40)));
    expect(scrollBy).toHaveBeenCalledTimes(1);
    width.mockRestore();
  });
});
