import { act, renderHook, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const getBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (p: string) => getBff(p) }));

import { useLoad } from '@/lib/useLoad';

beforeEach(() => vi.clearAllMocks());

describe('useLoad', () => {
  it('비어 있는 응답은 정상이고, ok인데 내용이 없으면 실패다', async () => {
    getBff.mockResolvedValueOnce({ ok: true, status: 200, data: [] });
    const { result, rerender } = renderHook(({ path }) => useLoad<unknown[]>(path), { initialProps: { path: '/a' } });
    expect(result.current.status).toBe('loading');
    await waitFor(() => expect(result.current).toMatchObject({ status: 'ready', data: [] }));
    getBff.mockResolvedValueOnce({ ok: true, status: 200, data: null });
    rerender({ path: '/b' });
    await waitFor(() => expect(result.current.status).toBe('failed'));
  });

  it('주소가 바뀌면 늦게 온 앞의 응답을 버린다', async () => {
    const finish: Record<string, (value: unknown) => void> = {};
    getBff.mockImplementation((path: string) => new Promise((resolve) => { finish[path] = resolve; }));
    const { result, rerender } = renderHook(({ path }) => useLoad<string>(path), { initialProps: { path: '/a' } });
    rerender({ path: '/b' });
    await act(async () => { finish['/b']({ ok: true, data: 'B' }); });
    await act(async () => { finish['/a']({ ok: true, data: 'A' }); });
    expect(result.current.data).toBe('B');
  });

  it('다른 주소에 갔다가 돌아오면 옛 결과 대신 새로 읽는다', async () => {
    getBff.mockImplementation(async (path: string) => ({ ok: true, status: 200, data: path }));
    const { result, rerender } = renderHook(({ path }) => useLoad<string>(path), { initialProps: { path: '/a' as string | null } });
    await waitFor(() => expect(result.current.data).toBe('/a'));
    rerender({ path: null });
    expect(result.current.status).toBe('idle');
    rerender({ path: '/a' });
    expect(result.current.status).toBe('loading');
    await waitFor(() => expect(result.current.data).toBe('/a'));
    getBff.mockReturnValue(new Promise(() => {}));
    rerender({ path: '/b' });
    rerender({ path: '/a' });
    expect(result.current.status).toBe('loading');
  });

  it('version이 바뀌면 같은 주소를 다시 읽는다', async () => {
    getBff.mockResolvedValue({ ok: true, status: 200, data: 1 });
    const { rerender } = renderHook(({ version }) => useLoad<number>('/a', version), { initialProps: { version: '1' } });
    await waitFor(() => expect(getBff).toHaveBeenCalledTimes(1));
    rerender({ version: '2' });
    await waitFor(() => expect(getBff).toHaveBeenCalledTimes(2));
  });

  it('다시 시도하면 읽는 중이 되고, 실패한 상태 코드를 알려 준다', async () => {
    getBff.mockResolvedValueOnce({ ok: false, status: 404 }).mockResolvedValueOnce({ ok: true, status: 200, data: 1 });
    const { result } = renderHook(() => useLoad<number>('/a'));
    await waitFor(() => expect(result.current).toMatchObject({ status: 'failed', code: 404 }));
    act(() => result.current.retry());
    expect(result.current.status).toBe('loading');
    await waitFor(() => expect(result.current.data).toBe(1));
  });

  it('주소가 없으면 읽지 않는다', () => {
    const { result } = renderHook(() => useLoad(null));
    expect(result.current.status).toBe('idle');
    expect(getBff).not.toHaveBeenCalled();
  });
});
