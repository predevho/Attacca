'use client';

import Link from 'next/link';
import { useRef, useState } from 'react';
import { AuthFrame } from '@/components/auth/AuthFrame';
import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import { StatusMessage } from '@/components/ui/StatusMessage';
import { postBff } from '@/lib/api';
import { authHref } from '@/lib/auth/authHref';
import { focusField } from '@/lib/focusField';
import { safeNext } from '@/lib/home/logic';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';

type LoginFormProps = {
  initialError: string | null;
  /** 로그인한 뒤 갈 곳. 사이트 밖 주소면 무시한다(safeNext). */
  next?: string | null;
  /** 방금 가입을 마치고 왔는가. */
  joined?: boolean;
  /** 방금 비밀번호를 새로 정하고 왔는가. */
  reset?: boolean;
  /** 방금 탈퇴를 신청하고 왔는가. */
  withdrawn?: boolean;
};

export function LoginForm({ initialError, next = null, joined = false, reset = false, withdrawn = false }: LoginFormProps) {
  const moveTo = useMoveFromHere();
  const formRef = useRef<HTMLFormElement | null>(null);
  const [form, setForm] = useState({ loginId: '', password: '' });
  const [checked, setChecked] = useState(false);
  const [error, setError] = useState<string | null>(initialError);
  const [pending, setPending] = useState(false);

  const loginIdError = checked && !form.loginId ? '아이디를 입력해 주세요.' : undefined;
  const passwordError = checked && !form.password ? '비밀번호를 입력해 주세요.' : undefined;

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault();
    if (pending) return;
    setChecked(true);
    setError(null);
    if (!form.loginId || !form.password) {
      focusField(formRef.current, form.loginId ? 'password' : 'loginId');
      return;
    }
    setPending(true);
    const res = await postBff<{ withdrawal?: boolean }>('/api/bff/login', form);
    // 화면이 바뀔 때까지 잠가 둔다. 뒤로 가기로 로그인 화면에 돌아오지 않게 자리를 바꾼다.
    if (res.ok) {
      if (res.data?.withdrawal) moveTo(authHref('/login/withdrawal', next), 'replace');
      else moveTo(safeNext(next), 'enter');
      return;
    }
    setPending(false);
    setError(res.message ?? '로그인하지 못했습니다. 다시 시도해 주세요.');
    focusField(formRef.current, 'password');
  }

  return (
    <AuthFrame title="로그인">
      {joined && <div className="mb-6"><StatusMessage tone="success">가입했습니다. 만든 아이디로 로그인해 주세요.</StatusMessage></div>}
      {reset && <div className="mb-6"><StatusMessage tone="success">비밀번호를 바꿨습니다. 새 비밀번호로 로그인해 주세요.</StatusMessage></div>}
      {withdrawn && <div className="mb-6"><StatusMessage tone="success">탈퇴를 신청했습니다. 7일 안에 로그인하면 취소할 수 있습니다.</StatusMessage></div>}
      <form ref={formRef} onSubmit={onSubmit} noValidate className="flex flex-col gap-5">
        <Field label="아이디" error={loginIdError}>
          <input data-field="loginId" value={form.loginId} readOnly={pending} onChange={(e) => setForm({ ...form, loginId: e.target.value })}
            autoComplete="username" autoCapitalize="none" spellCheck={false} aria-required className={INPUT_CLASS} />
        </Field>
        <Field label="비밀번호" error={passwordError}>
          <input data-field="password" type="password" value={form.password} readOnly={pending} onChange={(e) => setForm({ ...form, password: e.target.value })}
            autoComplete="current-password" aria-required className={INPUT_CLASS} />
        </Field>
        {error && <p role="alert" className="text-sm text-danger">{error}</p>}
        <Button type="submit" loading={pending} className="min-h-12">로그인</Button>
      </form>
      <p className="mt-2 text-sm">
        <Link href={authHref('/password-reset', next)} className="inline-flex min-h-11 items-center font-semibold underline underline-offset-4">아이디나 비밀번호를 잊으셨나요?</Link>
      </p>
      <p aria-hidden="true" className="my-5 flex items-center gap-3 text-sm text-ink-muted before:h-px before:flex-1 before:bg-line after:h-px after:flex-1 after:bg-line">또는</p>
      {/* 화면 이동이 아니라 카카오로 보내는 서버 주소라 Link를 쓰지 않는다. */}
      <a href={authHref('/api/bff/oauth/kakao/start', next)}
        className="flex min-h-12 items-center justify-center rounded-lg bg-[#FEE500] text-sm font-semibold text-black">카카오 로그인</a>
      <p className="mt-6 text-sm text-ink-muted">
        계정이 없으신가요?{' '}
        <Link href={authHref('/signup', next)} className="inline-flex min-h-11 items-center px-1 font-semibold text-ink underline underline-offset-4">회원가입</Link>
      </p>
    </AuthFrame>
  );
}
