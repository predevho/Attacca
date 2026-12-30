import { useRef } from 'react';
import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { SectionFailed } from '@/components/ui/SectionFailed';
import { useNickname } from '@/features/profile/hooks/useNickname';
import type { Me } from '@/lib/feed/types';
import { fullDateTime } from '@/lib/time/kst';

export function NicknameSection({ me: initial }: { me: Me }) {
  const { me, draft, request, loadFailed, pending, invalid, message, edit, submit, cancel, retry } = useNickname(initial);
  const headingRef = useRef<HTMLHeadingElement | null>(null);
  const inputRef = useRef<HTMLInputElement | null>(null);
  const waiting = me.verified && request?.status === 'PENDING';

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault();
    if (!await submit()) inputRef.current?.focus();
    else if (me.verified) headingRef.current?.focus(); // 신청서가 심사 상태로 바뀐다
  }

  async function onCancel() {
    await cancel();
    headingRef.current?.focus(); // 누른 버튼이 사라진다
  }

  function content() {
    if (loadFailed) return <div className="mt-4"><SectionFailed what="닉네임 변경 신청" onRetry={retry} /></div>;
    if (request === undefined) return <div className="mt-4"><ListSkeleton rows={1} /></div>;
    if (waiting) {
      return (
        <div className="mt-4 rounded-lg bg-surface-muted p-4">
          <p className="text-sm font-semibold text-ink-muted">심사 중</p>
          <p className="mt-1 break-words text-lg font-bold">{request.requestedNickname}</p>
          <p className="mt-1 text-sm text-ink-muted">{fullDateTime(request.createdAt)}에 신청했습니다. 승인될 때까지 지금 닉네임({me.nickname})을 그대로 씁니다.</p>
          <Button type="button" variant="secondary" loading={pending} onClick={() => void onCancel()} className="mt-3 min-h-11 px-4">신청 취소</Button>
        </div>
      );
    }
    return (
      <>
        {me.verified && request?.status === 'REJECTED' && (
          <div className="mt-4 rounded-lg bg-surface-muted p-4 text-sm">
            <p className="font-semibold">‘{request.requestedNickname}’ 신청이 거절됐습니다</p>
            <p className="mt-1 whitespace-pre-wrap break-words text-ink-muted">{request.decisionReason}</p>
          </div>
        )}
        <form onSubmit={(event) => void onSubmit(event)} noValidate className="mt-5 flex max-w-sm flex-col gap-4">
          <Field label={me.verified ? '새 닉네임' : '닉네임'} hint="2~20자. 로그인하지 않은 사람도 볼 수 있습니다." error={invalid}>
            <input ref={inputRef} value={draft} readOnly={pending} onChange={(event) => edit(event.target.value)}
              autoComplete="nickname" aria-required className={INPUT_CLASS} />
          </Field>
          <Button type="submit" loading={pending} className="min-h-11">{me.verified ? '변경 신청' : '닉네임 변경'}</Button>
        </form>
      </>
    );
  }

  return (
    <section aria-labelledby="nickname-heading" className="border-t border-line pt-6">
      <h2 ref={headingRef} tabIndex={-1} id="nickname-heading" className="text-lg font-bold outline-none">닉네임</h2>
      {me.verified && !waiting && (
        <p className="mt-1 text-sm text-ink-muted">인증 연주자의 닉네임은 관리자가 확인한 뒤에 바뀝니다. 심사하는 동안에도 지금 닉네임과 인증 표시는 그대로입니다.</p>
      )}
      {content()}
      <p role={message?.failed ? 'alert' : 'status'} className={`mt-3 text-sm empty:hidden ${message?.failed ? 'text-danger' : 'text-success'}`}>{message?.text}</p>
    </section>
  );
}
