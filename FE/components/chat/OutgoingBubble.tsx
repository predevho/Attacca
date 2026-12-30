import type { OutgoingMessage } from '@/lib/chat/outbox';

type OutgoingBubbleProps = {
  message: OutgoingMessage;
  onRetry: (clientMessageId: string) => void;
  onDiscard: (clientMessageId: string) => void;
};

const ACTION = 'inline-flex min-h-11 items-center px-2 font-medium';

/** 아직 저장되지 않은 내 메시지. 저장되면 MessageBubble로 바뀐다. */
export function OutgoingBubble({ message, onRetry, onDiscard }: OutgoingBubbleProps) {
  const failed = message.state !== 'sending';
  const unknown = message.state === 'unknown';
  return (
    <div className="flex flex-col items-end">
      <div className={`max-w-[85%] rounded-2xl px-3 py-2 text-sm ${failed ? 'border border-danger text-ink' : 'bg-brand text-on-brand'}`}>
        <p className="whitespace-pre-wrap break-all">{message.content}</p>
      </div>
      {failed ? (
        <div className="flex flex-wrap items-center justify-end text-xs">
          <span role="alert" className="mr-1 text-danger">{message.reason ?? (unknown ? '전송을 확인하지 못했습니다' : '보내지 못했습니다')}</span>
          <button type="button" onClick={() => onRetry(message.clientMessageId)} className={`${ACTION} text-ink`}>다시 보내기</button>
          <button type="button" onClick={() => onDiscard(message.clientMessageId)} className={`${ACTION} text-ink-muted`}>{unknown ? '화면에서 지우기' : '지우기'}</button>
        </div>
      ) : <span className="mt-0.5 text-xs text-ink-faint">보내는 중</span>}
    </div>
  );
}
