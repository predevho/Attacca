'use client';

import Link from 'next/link';
import { useEffect, useRef, useState } from 'react';
import { AuthFrame } from '@/components/auth/AuthFrame';
import { ConsentFields } from '@/components/auth/ConsentFields';
import { EmailVerification, type VerifiedEmail } from '@/components/auth/EmailVerification';
import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import { postBff } from '@/lib/api';
import { authHref } from '@/lib/auth/authHref';
import { validateSignup, type SignupForm as SignupValues } from '@/lib/auth/signupValidation';
import { focusField } from '@/lib/focusField';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';

const EMPTY: SignupValues = {
  loginId: '', password: '', passwordConfirm: '', nickname: '',
  agreedTerms: false, agreedPrivacy: false,
};
type TextKey = Exclude<keyof SignupValues, 'agreedTerms' | 'agreedPrivacy'>;

/** 이메일을 확인한 뒤 나머지를 쓴다. */
export function SignupForm({ next = null }: { next?: string | null }) {
  const [verified, setVerified] = useState<VerifiedEmail | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  // 이메일을 다시 확인하게 되더라도 쓴 내용은 남긴다.
  const [form, setForm] = useState<SignupValues>(EMPTY);

  return (
    <AuthFrame brand title="회원가입" lead={verified ? undefined : '먼저 이메일을 확인합니다.'}>
      {verified
        ? <SignupDetails verified={verified} next={next} form={form} setForm={setForm} onRestart={(message) => { setNotice(message); setVerified(null); }} />
        : <EmailVerification purpose="SIGNUP" notice={notice} onVerified={setVerified} />}
      <p className="mt-6 text-sm text-ink-muted">
        이미 계정이 있으신가요?{' '}
        <Link href={authHref('/login', next)} className="inline-flex min-h-11 items-center px-1 font-semibold text-ink underline underline-offset-4">로그인</Link>
      </p>
    </AuthFrame>
  );
}

type SignupDetailsProps = {
  verified: VerifiedEmail;
  next: string | null;
  form: SignupValues;
  setForm: (form: SignupValues) => void;
  onRestart: (message: string) => void;
};

function SignupDetails({ verified, next, form, setForm, onRestart }: SignupDetailsProps) {
  const moveTo = useMoveFromHere();
  const formRef = useRef<HTMLFormElement | null>(null);
  // 아직 쓰지 않은 칸을 처음부터 틀렸다고 하지 않는다. 벗어난 칸이나 제출한 뒤에만 알린다.
  const [touched, setTouched] = useState<Partial<Record<keyof SignupValues, boolean>>>({});
  const [submitted, setSubmitted] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  useEffect(() => focusField(formRef.current, 'loginId'), []);

  const errors = validateSignup(form);
  const errorOf = (key: keyof SignupValues) => (submitted || touched[key] ? errors[key] : undefined);
  const touch = (key: keyof SignupValues) => setTouched((current) => ({ ...current, [key]: true }));

  const bind = (key: TextKey) => ({
    'data-field': key,
    value: form[key],
    readOnly: pending,
    'aria-required': true,
    className: INPUT_CLASS,
    onChange: (event: React.ChangeEvent<HTMLInputElement>) => setForm({ ...form, [key]: event.target.value }),
    onBlur: () => { if (form[key]) touch(key); },
  });

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault();
    if (pending) return;
    setSubmitted(true);
    setError(null);
    const [firstInvalid] = Object.keys(errors);
    if (firstInvalid) { focusField(formRef.current, firstInvalid); return; }
    setPending(true);
    // 비밀번호 확인은 오타를 막는 용도라 서버로 보내지 않는다. 동의는 서버가 확인하고 이력을 남긴다.
    const { loginId, password, nickname, agreedTerms, agreedPrivacy } = form;
    const res = await postBff<{ restart?: boolean }>('/api/bff/signup', { ticketId: verified.ticketId, loginId, password, nickname: nickname.trim(), agreedTerms, agreedPrivacy });
    if (res.ok) { moveTo(authHref('/login', next, { joined: '1' }), 'replace'); return; }
    setPending(false);
    const message = res.message ?? '가입하지 못했습니다. 다시 시도해 주세요.';
    if (res.data?.restart) onRestart(message);
    else setError(message);
  }

  const matched = form.passwordConfirm !== '' && !errors.passwordConfirm;

  return (
    <form ref={formRef} onSubmit={onSubmit} noValidate className="flex flex-col gap-5">
      <p><strong className="break-all">{verified.email}</strong> <span className="text-success">확인했습니다</span></p>
      <Field label="아이디" hint="영문 소문자·숫자·밑줄 8~20자" error={errorOf('loginId')}>
        <input {...bind('loginId')} maxLength={20} autoComplete="username" autoCapitalize="none" spellCheck={false} />
      </Field>
      <Field label="비밀번호" hint="8자 이상 20자 이하" error={errorOf('password')}>
        <input {...bind('password')} type="password" maxLength={20} autoComplete="new-password" />
      </Field>
      <div>
        <Field label="비밀번호 확인" error={errorOf('passwordConfirm')}>
          <input {...bind('passwordConfirm')} type="password" maxLength={20} autoComplete="new-password" />
        </Field>
        <p role="status" className="text-sm text-success">{matched && <span className="mt-1 block">비밀번호가 일치합니다.</span>}</p>
      </div>
      <Field label="닉네임" hint="2~20자. 글과 댓글에 보이며, 로그인하지 않은 사람도 볼 수 있습니다." error={errorOf('nickname')}>
        <input {...bind('nickname')} autoComplete="nickname" />
      </Field>
      <ConsentFields
        values={form}
        errors={{ agreedTerms: errorOf('agreedTerms'), agreedPrivacy: errorOf('agreedPrivacy') }}
        onChange={(key, agreed) => { if (!pending) { setForm({ ...form, [key]: agreed }); touch(key); } }}
      />
      {error && <p role="alert" className="text-sm text-danger">{error}</p>}
      <Button type="submit" loading={pending} className="min-h-12">회원가입</Button>
    </form>
  );
}
