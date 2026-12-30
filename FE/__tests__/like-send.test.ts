import { beforeEach, describe, expect, it, vi } from 'vitest';

const postBff = vi.fn();
const getBff = vi.fn();
vi.mock('@/lib/api', () => ({ postBff: (...a: unknown[]) => postBff(...a), getBff: (...a: unknown[]) => getBff(...a), deleteBff: vi.fn() }));

import { likeStore } from '@/lib/feed/likeStore';

const POST = { id: 3, likedByMe: false, likeCount: 0 };

describe('좋아요 응답 해석', () => {
  beforeEach(() => { vi.clearAllMocks(); likeStore.clear(); });

  it.each([[200], [502], [undefined]])('상태 %s인 실패는 반영됐을 수 있으므로 서버를 읽어 확인한다', async (status) => {
    postBff.mockResolvedValue({ ok: false, status, message: 'x' });
    getBff.mockResolvedValue({ ok: true, status: 200, data: { likedByMe: true } });
    likeStore.toggle('post', POST, 1);
    await vi.waitFor(() => expect(likeStore.get('post', 3)).toMatchObject({ sending: false, wanted: true, failed: false }));
    expect(getBff).toHaveBeenCalledWith('/api/bff/feed/posts/3', 1);
  });

  it('거절(4xx)은 읽지 않고 되돌린다', async () => {
    postBff.mockResolvedValue({ ok: false, status: 404, message: 'x' });
    likeStore.toggle('post', POST, 1);
    await vi.waitFor(() => expect(likeStore.get('post', 3)).toMatchObject({ sending: false, wanted: false, failed: true }));
    expect(getBff).not.toHaveBeenCalled();
  });
});
