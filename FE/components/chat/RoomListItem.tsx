import Link from 'next/link';
import { RoomAvatar } from '@/components/chat/RoomAvatar';
import { VerifiedMark } from '@/components/ui/VerifiedMark';
import { lastMessageText, roomTime, summaryName, unreadText } from '@/lib/chat/room';
import type { RoomSummary } from '@/lib/chat/types';

/** 대화방 한 줄. 링크 이름에 이름, 시각, 마지막 메시지, 안 읽은 수가 모두 들어가도록 aria-label로 덮지 않는다. */
export function RoomListItem({ room, myId, now }: { room: RoomSummary; myId: number; now: Date }) {
  const unread = room.unreadCount > 0;
  const time = room.lastMessage?.createdAt;

  return (
    <li>
      <Link href={`/chat/${room.id}`} className="-mx-2 flex min-h-[74px] items-center gap-3 rounded-lg px-2 py-3 hover:bg-surface-muted">
        <RoomAvatar members={room.members} />
        <span className="flex min-w-0 flex-1 flex-col gap-0.5">
          <span className="flex items-center gap-1">
            <span className={`truncate ${unread ? 'font-bold' : 'font-semibold'}`}>{summaryName(room)}</span>
            {room.type === 'DIRECT' && room.members[0]?.verified && <VerifiedMark />}
            {room.type === 'GROUP' && (
              <span className="shrink-0 text-sm text-ink-muted"><span className="sr-only">{`참여자 ${room.participantCount}명`}</span><span aria-hidden="true">{room.participantCount}</span></span>
            )}
            {unread && <span className="sr-only">{`읽지 않은 메시지 ${room.unreadCount}개`}</span>}
            {time && <time dateTime={`${time}+09:00`} className="ml-auto shrink-0 pl-2 text-xs text-ink-muted">{roomTime(time, now)}</time>}
          </span>
          <span className="flex items-center gap-2">
            <span className={`min-w-0 flex-1 truncate text-sm ${unread ? 'font-medium text-ink' : 'text-ink-muted'}`}>{lastMessageText(room, myId)}</span>
            {unread && (
              <span aria-hidden="true" className="grid h-5 min-w-5 shrink-0 place-items-center rounded-full bg-brand px-1.5 text-xs font-semibold text-on-brand">
                {unreadText(room.unreadCount)}
              </span>
            )}
          </span>
        </span>
      </Link>
    </li>
  );
}
