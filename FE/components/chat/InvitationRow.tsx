import { RoomAvatar } from '@/components/chat/RoomAvatar';
import { Button } from '@/components/ui/Button';
import { MemberLink } from '@/components/ui/MemberLink';
import { roomName, roomTime } from '@/lib/chat/room';
import type { ChatInvitation } from '@/lib/chat/types';

type InvitationRowProps = {
  invitation: ChatInvitation;
  now: Date;
  busy: boolean;
  onAccept: () => void;
  onDecline: () => void;
};

/** 받은 단체방 초대 한 건. 수락하기 전에는 방에 들어갈 수 없어 링크 대신 단추를 둔다. */
export function InvitationRow({ invitation, now, busy, onAccept, onDecline }: InvitationRowProps) {
  const { title, members, participantCount, inviter, createdAt } = invitation;
  const name = roomName({ type: 'GROUP', title, others: members, otherCount: participantCount });
  return (
    <li className="flex gap-3 border-t border-line py-3">
      <RoomAvatar members={members} />
      <div className="min-w-0 flex-1">
        <p className="flex items-center gap-1">
          <span className="truncate font-semibold">{name}</span>
          <span className="shrink-0 text-sm text-ink-muted">{participantCount}명</span>
          <time dateTime={`${createdAt}+09:00`} className="ml-auto shrink-0 pl-2 text-xs text-ink-muted">{roomTime(createdAt, now)}</time>
        </p>
        <p className="text-sm text-ink-muted"><MemberLink member={inviter}>{inviter.nickname}</MemberLink> 님이 초대했습니다.</p>
        <div className="mt-2 flex gap-2">
          <Button type="button" variant="secondary" disabled={busy} aria-label={`${name} 초대 거절`} onClick={onDecline} className="min-h-11 flex-1">거절</Button>
          <Button type="button" disabled={busy} aria-label={`${name} 초대 수락`} onClick={onAccept} className="min-h-11 flex-1">수락</Button>
        </div>
      </div>
    </li>
  );
}
