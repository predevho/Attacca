import { proxyAuthed } from '@/lib/server/bffProxy';
import type { IdParams } from '@/lib/server/routeParams';

const path = async ({ params }: IdParams) => `/api/v1/members/${encodeURIComponent((await params).id)}/follow`;

/** 내가 이 회원을 팔로우하고 있는지. */
export async function GET(_request: Request, ctx: IdParams) {
  return proxyAuthed(await path(ctx));
}

export async function PUT(_request: Request, ctx: IdParams) {
  return proxyAuthed(await path(ctx), { method: 'PUT' });
}

export async function DELETE(_request: Request, ctx: IdParams) {
  return proxyAuthed(await path(ctx), { method: 'DELETE' });
}
