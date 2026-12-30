import { Button } from '@/components/ui/Button';
import type { RoomDetail } from '@/lib/chat/types';

type RoomGateProps = {
  room: RoomDetail;
  busy: boolean;
  onAccept: () => void;
  onDecline: () => void;
  onBlock: () => void;
  onUnblock: () => void;
};

/** 지금은 메시지를 쓸 수 없는 1:1인지. */
export function isGated(room: RoomDetail): boolean {
  return room.blockedByMe || room.phase === 'WAITING' || room.phase === 'REQUESTED' || room.phase === 'DECLINED';
}

/** 메시지를 쓸 수 없는 1:1에서 입력창 자리에 이유와 할 수 있는 일을 보인다. */
export function RoomGate({ room, busy, onAccept, onDecline, onBlock, onUnblock }: RoomGateProps) {
  const wide = 'min-h-11 flex-1 px-4';
  return (
    <footer role="contentinfo" className="shrink-0 border-t border-line px-2 pb-[max(0.75rem,env(safe-area-inset-bottom))] pt-3 text-center text-sm">
      {room.blockedByMe ? (
        <>
          <p className="mb-3 text-ink-muted">차단한 회원입니다. 차단을 풀어야 메시지를 주고받을 수 있습니다.</p>
          <div className="flex"><Button type="button" variant="secondary" disabled={busy} onClick={onUnblock} className={wide}>차단 해제</Button></div>
        </>
      ) : room.phase === 'WAITING' ? (
        <p role="status" className="py-2 text-ink-muted">메시지 요청을 보냈습니다. 상대가 수락하면 대화를 이어갈 수 있습니다.</p>
      ) : (
        <>
          <p className="mb-3 text-ink-muted">
            {room.phase === 'DECLINED' ? '거절한 요청입니다. 마음이 바뀌면 수락할 수 있습니다.'
              : '처음 연락한 회원입니다. 수락하면 서로 메시지를 주고받을 수 있고, 거절해도 상대에게 알리지 않습니다.'}
          </p>
          <div className="flex gap-2">
            <Button type="button" variant="secondary" disabled={busy} onClick={onBlock} className="min-h-11 px-4 text-danger">차단</Button>
            {room.phase === 'REQUESTED' && <Button type="button" variant="secondary" disabled={busy} onClick={onDecline} className={wide}>거절</Button>}
            <Button type="button" disabled={busy} onClick={onAccept} className={wide}>수락</Button>
          </div>
        </>
      )}
    </footer>
  );
}
