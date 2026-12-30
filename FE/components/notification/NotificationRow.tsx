import Link from 'next/link';
import { RelativeTime } from '@/components/ui/RelativeTime';
import { headlineOf, hrefOf } from '@/lib/notification/content';
import type { Notification } from '@/lib/notification/types';

type NotificationRowProps = { notification: Notification; now: Date; onOpen: (notification: Notification) => void };

/** 알림 한 줄. 무슨 일인지, 무엇에 대한 것인지, 사유 순서로 쓴다. 읽지 않은 것은 점과 굵은 글씨로 구분한다. */
export function NotificationRow({ notification, now, onOpen }: NotificationRowProps) {
  const { read, subject, detail, createdAt } = notification;
  return (
    <li className="relative flex gap-3 border-t border-line py-4 hover:bg-surface-muted/50">
      <span aria-hidden="true" className={`mt-2 size-2 shrink-0 rounded-full ${read ? '' : 'bg-brand'}`} />
      <div className="min-w-0 flex-1">
        <div className="flex items-baseline justify-between gap-3">
          <p className={read ? 'text-ink-muted' : 'font-semibold'}>
            {/* 새 탭으로 열어도 읽은 것이 되도록 onNavigate가 아니라 onClick에서 알린다. */}
            <Link href={hrefOf(notification)} onClick={() => onOpen(notification)} className="after:absolute after:inset-0">
              {!read && <><span className="sr-only">읽지 않음.</span>{' '}</>}{headlineOf(notification)}
            </Link>
          </p>
          <RelativeTime value={createdAt} now={now} />
        </div>
        {subject && <p className="mt-0.5 truncate text-sm text-ink-muted">{subject}</p>}
        {detail && <p className="mt-2 whitespace-pre-wrap rounded-lg bg-surface-muted px-3 py-2 text-sm leading-relaxed wrap-anywhere">{detail}</p>}
      </div>
    </li>
  );
}
