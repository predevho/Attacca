import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useNow } from '@/lib/useNow';

beforeEach(() => { vi.useFakeTimers(); vi.setSystemTime('2026-12-29T14:59:55+09:00'); });
afterEach(() => { vi.useRealTimers(); });

describe('useNow', () => {
  it('들어온 때와 상관없이 분이 바뀌는 순간 갱신하고, 그 뒤로도 매 분 이어진다', () => {
    const { result } = renderHook(() => useNow());
    act(() => { vi.advanceTimersByTime(4_999); });
    expect(result.current.toISOString()).toBe('2026-12-29T05:59:55.000Z');
    act(() => { vi.advanceTimersByTime(1); });
    expect(result.current.toISOString()).toBe('2026-12-29T06:00:00.000Z');
    act(() => { vi.advanceTimersByTime(60_000); });
    expect(result.current.toISOString()).toBe('2026-12-29T06:01:00.000Z');
  });

  it('화면을 떠나면 타이머를 남기지 않는다', () => {
    const { unmount } = renderHook(() => useNow());
    unmount();
    expect(vi.getTimerCount()).toBe(0);
  });
});
