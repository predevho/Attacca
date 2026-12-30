import { proxyAuthed } from '@/lib/server/bffProxy';

export async function PUT(request: Request, { params }: { params: Promise<{ topic: string }> }) {
  const { topic } = await params;
  return proxyAuthed(`/api/v1/notifications/email-settings/${encodeURIComponent(topic)}`, { method: 'PUT', body: await request.text() });
}
