import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import { useMemberWithdrawal } from '@/features/profile/hooks/useMemberWithdrawal';
import type { AccountLock } from '@/features/profile/model/accountLock';
import type { Me } from '@/lib/feed/types';
import { useFocusBack } from '@/lib/useFocusBack';

export function WithdrawSection({ me, ...lock }: AccountLock & { me: Me }) {
  const { inputRef, open, secret, codeSent, pending, error, status, setOpen, setSecret, sendCode, request, close } = useMemberWithdrawal(me, lock);
  const openButtonRef = useFocusBack(open);
  const askCode = !me.hasPassword;

  return (
    <section aria-labelledby="withdraw-heading" className="mt-10 border-t border-line pt-6">
      <h2 id="withdraw-heading" className="text-lg font-bold">회원 탈퇴</h2>
      <p className="mt-1 text-sm">
        신청하면 모든 기기에서 로그아웃됩니다. 7일 안에 로그인하면 취소할 수 있고, 그 뒤에는 아이디·이메일·닉네임·프로필이 지워져 <b>되돌릴 수 없습니다.</b>
      </p>
      <p className="mt-1 text-sm text-ink-muted">
        이미 올린 글과 댓글은 남고 작성자만 “탈퇴한회원”으로 바뀝니다. 글까지 지우려면 탈퇴 전에 직접 지워 주세요.
      </p>

      {!open ? (
        <Button ref={openButtonRef} type="button" variant="secondary" onClick={() => setOpen(true)} className="mt-4 min-h-11 px-4">탈퇴하기</Button>
      ) : (
        <form noValidate onSubmit={(event) => { event.preventDefault(); void request(); }} className="mt-5 max-w-sm">
          {askCode && !codeSent ? (
            <p className="text-sm">본인인지 확인하려고 가입한 이메일로 여섯 자리 코드를 보냅니다.</p>
          ) : (
            <Field label={askCode ? '여섯 자리 코드' : '비밀번호 확인'}>
              {askCode
                ? <input key="code" ref={inputRef} autoFocus value={secret} readOnly={pending === 'request'} inputMode="numeric" autoComplete="one-time-code" aria-required
                    onChange={(event) => setSecret(event.target.value.replace(/\D/g, '').slice(0, 6))} className={`${INPUT_CLASS} text-xl tracking-[0.4em]`} />
                : <input key="password" ref={inputRef} autoFocus type="password" value={secret} readOnly={pending === 'request'} autoComplete="current-password" aria-required
                    onChange={(event) => setSecret(event.target.value)} className={INPUT_CLASS} />}
            </Field>
          )}
          {error && <p role="alert" className="mt-2 text-sm text-danger">{error}</p>}
          <p role="status" className="mt-2 text-sm text-ink-muted empty:hidden">{status}</p>
          <div className="mt-3 flex flex-wrap gap-2">
            {askCode && !codeSent
              ? <Button type="button" autoFocus loading={pending === 'send'} disabled={lock.locked} onClick={() => void sendCode()} className="min-h-11 px-4">코드 받기</Button>
              : <Button type="submit" variant="danger" loading={pending === 'request'} disabled={lock.locked || pending !== null} className="min-h-11 px-4">탈퇴 신청</Button>}
            {askCode && codeSent && (
              <Button type="button" variant="secondary" loading={pending === 'send'} disabled={pending !== null} onClick={() => void sendCode()} className="min-h-11 px-4">코드 다시 보내기</Button>
            )}
            <Button type="button" variant="secondary" disabled={pending !== null} onClick={close} className="min-h-11 px-4">취소</Button>
          </div>
        </form>
      )}
    </section>
  );
}
