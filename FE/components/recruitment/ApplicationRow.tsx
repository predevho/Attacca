import Link from 'next/link';
import { CancelWithReason } from '@/components/ui/CancelWithReason';
import { CancellationNotice } from '@/components/recruitment/CancellationNotice';
import { labelOf } from '@/lib/recruitment/instruments';
import { applicationStatusLabel, isUnanswerable } from '@/lib/recruitment/logic';
import type { Application, InstrumentOption } from '@/lib/recruitment/types';

type ApplicationRowProps = {
  application: Application;
  options: InstrumentOption[];
  pending?: boolean;
  /** 다른 지원을 처리하는 중이라 누를 수 없다. */
  locked?: boolean;
  /** 이 지원을 처리하다 실패한 이유. */
  error?: string;
  /** 방금 이 화면에서 취소했다. */
  justCanceled?: boolean;
  onWithdraw: (applicationId: number) => void;
  onCancel: (applicationId: number, reason: string) => void;
};

/** 내 지원 목록의 한 줄. 삭제됐거나 지금 볼 수 없는 공고는 링크로 만들지 않는다. */
export function ApplicationRow({
  application, options, pending = false, locked = false, error, justCanceled = false, onWithdraw, onCancel,
}: ApplicationRowProps) {
  const { id, status, postingTitle, postingState } = application;
  const unanswerable = isUnanswerable(application);
  const title = postingTitle ?? '삭제된 공고';
  return (
    <li className="border-t border-line py-4">
      <div className="flex items-baseline justify-between gap-3">
        <h2 className="min-w-0 text-[17px] font-semibold leading-snug">
          {postingState === 'VISIBLE' || postingState === 'ABANDONED'
            ? <Link href={`/recruitments/${application.postingId}`}>{title}</Link>
            : <span className="text-ink-muted">{title}</span>}
        </h2>
        <span className={`shrink-0 text-sm ${status === 'ACCEPTED' ? 'font-semibold text-success' : 'text-ink-muted'}`}>{unanswerable ? '처리되지 않음' : applicationStatusLabel(status)}</span>
      </div>
      {postingState === 'HIDDEN' && <p className="mt-1 text-sm text-ink-muted">지금은 공고를 볼 수 없습니다.</p>}
      {unanswerable && <p className="mt-1 text-sm text-ink-muted">{postingState === 'DELETED' ? '공고가 삭제되어' : '작성자가 탈퇴해'} 답을 받을 수 없습니다.</p>}
      <p className="mt-1 text-sm font-semibold">{labelOf(application.instrument, options)}</p>
      <p className="mt-1 line-clamp-3 whitespace-pre-wrap break-words text-sm text-ink-muted">{application.message}</p>
      {application.cancellation && <CancellationNotice cancellation={application.cancellation} viewer="APPLICANT" focusOnShow={justCanceled} />}
      {error && <p role="alert" className="mt-2 text-sm text-danger">{error}</p>}
      {status === 'PENDING' && (
        <button type="button" onClick={() => onWithdraw(id)} disabled={pending || locked}
          aria-label={`${title} ${pending ? '철회 중' : '지원 철회'}`}
          className="mt-2 min-h-11 rounded-lg border border-line px-4 text-sm disabled:opacity-50">{pending ? '철회 중…' : '지원 철회'}</button>
      )}
      {status === 'ACCEPTED' && (
        <CancelWithReason label="참여 취소" target={title} reader="작성자" pending={pending} locked={locked}
          onCancel={(reason) => onCancel(id, reason)} />
      )}
    </li>
  );
}
