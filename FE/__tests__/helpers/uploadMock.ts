import { vi } from 'vitest';

/** 파일을 실제로 올리지 않게 막는다. 고른 파일이 올릴 수 있는 것인지 보는 규칙은 그대로 쓴다. */
export const uploadFile = vi.fn();

export async function mockUploads(original: () => Promise<unknown>) {
  return { ...(await original() as object), uploadFile: (...args: unknown[]) => uploadFile(...args) };
}
