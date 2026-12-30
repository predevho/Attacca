import type { RefObject } from 'react';
import { BackLink } from '@/components/ui/BackLink';
import { MoreMenu } from '@/components/ui/MoreMenu';
import { roomName } from '@/lib/chat/room';
import type { Me } from '@/lib/feed/types';
import type { RoomDetail } from '@/lib/chat/types';

const MAX_OPEN_PARTICIPANTS = 6;

type ChatRoomHeaderProps = {
  room: RoomDetail | null;
  me: Me | null;
  /** 초대나 나가기를 처리하는 중. */
  busy?: boolean;
  /** 초대 칸이 닫힐 때 초점을 돌려줄 단추. */
  inviteRef?: RefObject<HTMLButtonElement | null>;
  onToggleInvite: () => void;
  onLeave: () => void;
  /** 1:1의 상대를 차단하거나 푼다. */
  onToggleBlock?: () => void;
};

export function ChatRoomHeader({ room, me, busy = false, inviteRef, onToggleInvite, onLeave, onToggleBlock }: ChatRoomHeaderProps) {
  const isGroup = room?.type === 'GROUP';
  const others = room?.participants.filter((participant) => participant.id !== me?.id) ?? [];
  // 내가 누구인지 모르면 상대도 알 수 없다. 내 이름이 잠깐 섞여 보이지 않게 비워 둔다.
  const headerName = room && (room.title || me)
    ? roomName({ type: room.type, title: room.title, others, otherCount: others.length })
    : '';

  return (
    <>
      <div className="mb-2 flex items-center gap-2">
        <span className="shrink-0"><BackLink href="/chat">채팅</BackLink></span>
        <h1 className="min-w-0 truncate font-semibold">{headerName}</h1>
        {isGroup && (
          <div className="ml-auto flex shrink-0">
            <button ref={inviteRef} type="button" onClick={onToggleInvite} className="min-h-11 px-2 text-sm text-ink-muted">초대</button>
            <button type="button" aria-disabled={busy} onClick={busy ? undefined : onLeave} className="min-h-11 px-2 text-sm text-ink-muted">나가기</button>
          </div>
        )}
        {room?.type === 'DIRECT' && me && onToggleBlock && (
          <div className="ml-auto shrink-0">
            <MoreMenu label="대화 메뉴" disabled={busy} items={[{ label: room.blockedByMe ? '차단 해제' : '차단', onSelect: onToggleBlock, danger: !room.blockedByMe }]} />
          </div>
        )}
      </div>

      {isGroup && room && (
        // 사람이 많으면 접어 둔다. 펼쳐도 대화가 가려지지 않게 높이를 제한한다.
        <details role="group" aria-label="참여자" open={room.participants.length <= MAX_OPEN_PARTICIPANTS} className="mb-2">
          <summary className="flex min-h-11 w-fit cursor-pointer items-center text-sm text-ink-muted">참여자 {room.participants.length}명{room.invited.length > 0 && ` · 수락 대기 ${room.invited.length}명`}</summary>
          <div tabIndex={0} className="flex max-h-28 flex-wrap gap-1.5 overflow-y-auto">
          {room.participants.map((participant) => (
            <span key={participant.id} className="rounded-full bg-surface-muted px-2.5 py-1 text-xs text-ink-muted">
              {participant.nickname}{participant.id === me?.id ? ' (나)' : ''}
            </span>
          ))}
          {room.invited.map((member) => (
            <span key={member.id} className="rounded-full border border-dashed border-line px-2.5 py-1 text-xs text-ink-muted">{member.nickname} · 수락 대기</span>
          ))}
          </div>
        </details>
      )}
    </>
  );
}
