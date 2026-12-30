import { proxyAuthed } from '@/lib/server/bffProxy';

/** 한 기기에서 로그아웃한다. */
export async function DELETE(_request: Request, { params }: { params: Promise<{ sid: string }> }) {
  const { sid } = await params;
  return proxyAuthed(`/api/members/me/sessions/${encodeURIComponent(sid)}`, { method: 'DELETE' });
}
