import { Avatar } from '@/components/ui/Avatar';
import type { Author } from '@/lib/feed/types';

/** 방의 얼굴. 상대가 한 명이면 한 명을 크게, 여럿이면 네 명까지 모아 보여준다. */
export function RoomAvatar({ members }: { members: Author[] }) {
  if (members.length === 0) return <span aria-hidden="true" className="size-[50px] shrink-0 rounded-full bg-surface-muted" />;
  if (members.length === 1) return <Avatar member={members[0]} size="lg" />;
  if (members.length === 2) {
    return (
      <span className="relative size-[50px] shrink-0">
        <span className="absolute left-0 top-0"><Avatar member={members[0]} size="sm" /></span>
        <span className="absolute bottom-0 right-0 rounded-full ring-2 ring-paper"><Avatar member={members[1]} size="sm" /></span>
      </span>
    );
  }
  return (
    <span className="flex size-[50px] shrink-0 flex-wrap content-center justify-center gap-0.5">
      {members.slice(0, 4).map((member) => <Avatar key={member.id} member={member} size="xs" />)}
    </span>
  );
}
