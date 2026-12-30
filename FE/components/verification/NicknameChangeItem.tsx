import { useState } from 'react';
import Link from 'next/link';
import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import { fullDateTime } from '@/lib/time/kst';
import { validateReason } from '@/lib/verification/logic';
import type { NicknameChange } from '@/lib/verification/nicknameChange';

const ERASED = '지워진 이름';

type NicknameChangeItemProps = {
  change: NicknameChange;
  /** 다른 신청을 처리하는 중이면 누를 수 없다. */
  busy: boolean;
  onApprove: () => void;
  onReject: (reason: string) => void;
};

/** 관리자가 보는 닉네임 변경 신청 하나. */
export function NicknameChangeItem({ change, busy, onApprove, onReject }: NicknameChangeItemProps) {
  const [rejecting, setRejecting] = useState(false);
  const [reason, setReason] = useState('');
  const [error, setError] = useState<string | undefined>();
  const requested = change.requestedNickname ?? ERASED;

  function reject(event: React.FormEvent) {
    event.preventDefault();
    const problem = validateReason(reason) ?? undefined;
    setError(problem);
    if (!problem) onReject(reason.trim());
  }

  return (
    <li className="border-b border-line py-4">
      <p className="break-words">
        <span className="text-ink-muted">{change.previousNickname ?? ERASED}</span>
        <span aria-hidden="true" className="mx-2 text-ink-faint">→</span><span className="sr-only">에서 </span>
        <b>{requested}</b>
      </p>
      <p className="mt-1 text-[13px] text-ink-muted">
        {fullDateTime(change.createdAt)} 신청{change.decidedAt && ` · ${fullDateTime(change.decidedAt)} 처리`}
      </p>
      {change.decisionReason && <p className="mt-1 whitespace-pre-wrap break-words text-sm">거절 사유: {change.decisionReason}</p>}
      {change.status === 'PENDING' && (
        <>
          <Link href={`/members/${change.memberId}`} className="mt-1 inline-flex min-h-11 items-center text-sm font-semibold underline underline-offset-4">프로필 확인</Link>
          {rejecting ? (
            <form onSubmit={reject} noValidate className="mt-1 max-w-lg">
              <Field label="거절 사유" hint="신청한 회원에게 그대로 보입니다." error={error}>
                <textarea autoFocus value={reason} maxLength={500} readOnly={busy} aria-required onChange={(event) => setReason(event.target.value)} className={`${INPUT_CLASS} h-24`} />
              </Field>
              <div className="mt-3 flex gap-2">
                <Button type="submit" variant="danger" disabled={busy} className="min-h-11 px-4">거절하기</Button>
                <Button type="button" variant="secondary" disabled={busy} onClick={() => { setRejecting(false); setError(undefined); }} className="min-h-11 px-4">닫기</Button>
              </div>
            </form>
          ) : (
            <div className="mt-1 flex gap-2">
              <Button type="button" disabled={busy} aria-label={`${requested} 승인`} onClick={onApprove} className="min-h-11 px-4">승인</Button>
              <Button type="button" variant="secondary" disabled={busy} aria-label={`${requested} 거절`} onClick={() => setRejecting(true)} className="min-h-11 px-4">거절</Button>
            </div>
          )}
        </>
      )}
    </li>
  );
}
