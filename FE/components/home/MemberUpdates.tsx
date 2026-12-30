'use client';

import { HomeSection } from '@/components/home/HomeSection';
import { RoomListItem } from '@/components/chat/RoomListItem';
import { SectionFailed } from '@/components/ui/SectionFailed';
import type { RoomSummary } from '@/lib/chat/types';
import type { CursorPage, Me } from '@/lib/feed/types';
import { useLoad } from '@/lib/useLoad';

const MAX_ROOMS = 3;

/** 회원에게만 보이는 칸. 회원인 것이 확인된 뒤에 그려서 비회원이 막힌 주소를 부르지 않는다. */
export function MemberUpdates({ me, now }: { me: Me; now: Date }) {
  // 최근 대화 한 쪽에서 고른다. 새 메시지가 오면 방이 맨 위로 올라오므로 안 읽은 방은 대개 이 안에 있다.
  const rooms = useLoad<CursorPage<RoomSummary, string>>('/api/bff/chat/rooms', '', me.id);
  const unread = rooms.data?.items.filter((room) => room.unreadCount > 0).slice(0, MAX_ROOMS) ?? [];

  if (unread.length === 0 && rooms.status !== 'failed') return null;
  return (
    <HomeSection id="unread-heading" title="안 읽은 대화" more={{ href: '/chat', label: '채팅 보기' }}>
      {rooms.status === 'failed'
        ? <SectionFailed what="대화" onRetry={rooms.retry} />
        : <ul className="border-t border-line pt-1">{unread.map((room) => <RoomListItem key={room.id} room={room} myId={me.id} now={now} />)}</ul>}
    </HomeSection>
  );
}
