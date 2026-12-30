import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import { usePasswordChange } from '@/features/profile/hooks/usePasswordChange';
import type { AccountLock } from '@/features/profile/model/accountLock';
import type { PasswordChangeForm as PasswordChangeValues } from '@/lib/auth/passwordChangeValidation';

export function PasswordChangeForm({ onChanged, ...lock }: AccountLock & { onChanged?: () => void }) {
  const { formRef, form, errorOf, pending, error, done, setField, touch, submit } = usePasswordChange(lock, onChanged);

  const bind = (key: keyof PasswordChangeValues) => ({
    'data-field': key,
    type: 'password',
    value: form[key],
    readOnly: pending,
    'aria-required': true,
    className: INPUT_CLASS,
    onChange: (event: React.ChangeEvent<HTMLInputElement>) => setField(key, event.target.value),
    onBlur: () => { if (form[key]) touch(key); },
  });

  return (
    <section aria-labelledby="password-heading" className="mt-10 border-t border-line pt-6">
      <h2 id="password-heading" className="text-lg font-bold">비밀번호 변경</h2>
      <p className="mt-1 text-sm text-ink-muted">이 기기는 그대로 쓸 수 있고, 다른 기기는 바로 로그아웃됩니다. 카카오로만 가입했다면 비밀번호가 없어 바꿀 수 없습니다.</p>
      <form ref={formRef} onSubmit={submit} noValidate className="mt-5 flex max-w-sm flex-col gap-5">
        <Field label="현재 비밀번호" error={errorOf('currentPassword')}>
          <input {...bind('currentPassword')} autoComplete="current-password" />
        </Field>
        <Field label="새 비밀번호" hint="8자 이상 20자 이하" error={errorOf('newPassword')}>
          <input {...bind('newPassword')} autoComplete="new-password" />
        </Field>
        <Field label="새 비밀번호 확인" error={errorOf('newPasswordConfirm')}>
          <input {...bind('newPasswordConfirm')} autoComplete="new-password" />
        </Field>
        {error && <p role="alert" className="text-sm text-danger">{error}</p>}
        <Button type="submit" loading={pending} disabled={lock.locked} className="min-h-11">비밀번호 변경</Button>
        <p role="status" className="text-sm text-success">{done && '비밀번호를 바꿨습니다.'}</p>
      </form>
    </section>
  );
}
