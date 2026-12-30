import { proxyAuthed } from '@/lib/server/bffProxy';

type InvitationParams = { params: Promise<{ id: string; invitationId: string }> };

export async function POST(_request: Request, { params }: InvitationParams) {
  const { id, invitationId } = await params;
  return proxyAuthed(`/api/v1/chat/rooms/${id}/invitations/${invitationId}/decline`, { method: 'POST' });
}
