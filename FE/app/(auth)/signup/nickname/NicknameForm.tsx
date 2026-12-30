'use client';

import Link from 'next/link';
import { useRef, useState } from 'react';
import { AuthFrame } from '@/components/auth/AuthFrame';
import { ConsentFields } from '@/components/auth/ConsentFields';
import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import { postBff } from '@/lib/api';
import { authHref } from '@/lib/auth/authHref';
import { validateOnboarding } from '@/lib/auth/signupValidation';
import { focusField } from '@/lib/focusField';
import { safeNext } from '@/lib/home/logic';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';

/** 카카오로 처음 온 회원이 가입을 마치는 화면. */
export function NicknameForm({ next = null }: { next?: string | null }) {
  const moveTo = useMoveFromHere();
  const formRef = useRef<HTMLFormElement | null>(null);
  const [form, setForm] = useState({ nickname: '', agreedTerms: false, agreedPrivacy: false });
  const [submitted, setSubmitted] = useState(false);
  const [error, setError] = useState<string | null>(null);
  /** 가입을 마칠 수 있는 시간이 지났다. 카카오 로그인부터 다시 해야 한다. */
  const [expired, setExpired] = useState(false);
  const [pending, setPending] = useState(false);

  const errors = validateOnboarding(form);
  const shown = submitted ? errors : {};

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault();
    if (pending) return;
    setSubmitted(true);
    setError(null);
    const [firstInvalid] = Object.keys(errors);
    if (firstInvalid) { focusField(formRef.current, firstInvalid); return; }
    setPending(true);
    const res = await postBff('/api/bff/members/me', { ...form, nickname: form.nickname.trim() });
    if (res.ok) { moveTo(safeNext(next), 'enter'); return; }
    setPending(false);
    if (res.status === 401) setExpired(true);
    else setError(res.message ?? '저장하지 못했습니다. 다시 시도해 주세요.');
  }

  return (
    <AuthFrame brand title="닉네임 설정" lead="Attacca에서 쓸 이름을 정하면 가입이 끝납니다.">
      <form ref={formRef} onSubmit={onSubmit} noValidate className="flex flex-col gap-5">
        <Field label="닉네임" hint="2~20자. 글과 댓글에 보이며, 로그인하지 않은 사람도 볼 수 있습니다." error={shown.nickname}>
          <input data-field="nickname" value={form.nickname} readOnly={pending} onChange={(e) => setForm({ ...form, nickname: e.target.value })}
            autoComplete="nickname" aria-required className={INPUT_CLASS} />
        </Field>
        <ConsentFields values={form} errors={shown} onChange={(key, agreed) => { if (!pending) setForm({ ...form, [key]: agreed }); }} />
        {error && <p role="alert" className="text-sm text-danger">{error}</p>}
        {expired && (
          <p role="alert" className="text-sm text-danger">
            시간이 지나 가입을 마칠 수 없습니다.{' '}
            <Link href={authHref('/login', next)} className="inline-flex min-h-11 items-center font-semibold underline underline-offset-4">카카오 로그인부터 다시 하기</Link>
          </p>
        )}
        <Button type="submit" loading={pending} className="min-h-12">닉네임 저장</Button>
      </form>
    </AuthFrame>
  );
}
