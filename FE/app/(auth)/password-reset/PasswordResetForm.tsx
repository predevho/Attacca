'use client';

import Link from 'next/link';
import { useEffect, useRef, useState } from 'react';
import { AuthFrame } from '@/components/auth/AuthFrame';
import { EmailVerification, type VerifiedEmail } from '@/components/auth/EmailVerification';
import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import { postBff } from '@/lib/api';
import { authHref } from '@/lib/auth/authHref';
import { newPasswordErrors } from '@/lib/auth/signupValidation';
import { focusField } from '@/lib/focusField';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';

export function PasswordResetForm({ next }: { next: string | null }) {
  const [verified, setVerified] = useState<VerifiedEmail | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  return (
    <AuthFrame title="비밀번호 재설정" lead={verified ? undefined : '가입한 이메일로 아이디와 확인 코드를 보냅니다.'}>
      {verified
        ? <NewPassword verified={verified} next={next} onRestart={(message) => { setNotice(message); setVerified(null); }} />
        : <EmailVerification purpose="PASSWORD_RESET" notice={notice} onVerified={setVerified} />}
      <p className="mt-6 text-sm">
        <Link href={authHref('/login', next)} className="inline-flex min-h-11 items-center font-semibold underline underline-offset-4">로그인으로 돌아가기</Link>
      </p>
    </AuthFrame>
  );
}

function NewPassword({ verified, next, onRestart }: { verified: VerifiedEmail; next: string | null; onRestart: (message: string) => void }) {
  const moveTo = useMoveFromHere();
  const formRef = useRef<HTMLFormElement | null>(null);
  const [form, setForm] = useState({ password: '', passwordConfirm: '' });
  const [checked, setChecked] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const errors = newPasswordErrors(form);

  useEffect(() => focusField(formRef.current, 'password'), []);

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault();
    if (pending) return;
    setChecked(true);
    setError(null);
    const [firstInvalid] = Object.keys(errors);
    if (firstInvalid) { focusField(formRef.current, firstInvalid); return; }
    setPending(true);
    const res = await postBff<{ restart?: boolean }>('/api/bff/password-reset', { ticketId: verified.ticketId, newPassword: form.password });
    if (res.ok) { moveTo(authHref('/login', next, { reset: '1' }), 'replace'); return; }
    setPending(false);
    const message = res.message ?? '비밀번호를 바꾸지 못했습니다. 다시 시도해 주세요.';
    if (res.data?.restart) onRestart(message);
    else setError(message);
  }

  const bind = (key: keyof typeof form) => ({
    'data-field': key, type: 'password', value: form[key], readOnly: pending, maxLength: 20, autoComplete: 'new-password',
    'aria-required': true, className: INPUT_CLASS,
    onChange: (event: React.ChangeEvent<HTMLInputElement>) => setForm({ ...form, [key]: event.target.value }),
  });

  return (
    <form ref={formRef} onSubmit={onSubmit} noValidate className="flex flex-col gap-5">
      <p>새 비밀번호를 정하면 로그인한 모든 기기에서 로그아웃됩니다.</p>
      <Field label="새 비밀번호" hint="8자 이상 20자 이하" error={checked ? errors.password : undefined}><input {...bind('password')} /></Field>
      <Field label="새 비밀번호 확인" error={checked ? errors.passwordConfirm : undefined}><input {...bind('passwordConfirm')} /></Field>
      {error && <p role="alert" className="text-sm text-danger">{error}</p>}
      <Button type="submit" loading={pending} className="min-h-12">비밀번호 바꾸기</Button>
    </form>
  );
}
