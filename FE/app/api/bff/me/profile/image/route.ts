import { proxyAuthed } from '@/lib/server/bffProxy';

/** 올려 둔 파일을 프로필 사진으로 쓴다. */
export async function PUT(request: Request) {
  return proxyAuthed('/api/members/me/profile/image', { method: 'PUT', body: await request.text() });
}
