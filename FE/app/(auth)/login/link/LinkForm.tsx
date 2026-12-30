'use client';

import Link from 'next/link';
import { useRef, useState } from 'react';
import { AuthFrame } from '@/components/auth/AuthFrame';
import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import { postBff } from '@/lib/api';
import { authHref } from '@/lib/auth/authHref';
import { focusField } from '@/lib/focusField';
import { safeNext } from '@/lib/home/logic';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';

export function LinkForm({ next, ticketId }: { next: string | null; ticketId: string }) {
  const moveTo = useMoveFromHere();
  const formRef = useRef<HTMLFormElement | null>(null);
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  function fail(message: string) {
    setError(message);
    focusField(formRef.current, 'password');
  }

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault();
    if (pending) return;
    if (!password) { fail('비밀번호를 입력해 주세요.'); return; }
    setError(null);
    setPending(true);
    const res = await postBff<{ restart?: string; withdrawal?: boolean }>('/api/bff/oauth/link', { ticketId, password });
    // 화면이 바뀔 때까지 잠가 둔다.
    if (res.ok) {
      const restart = res.data?.restart;
      if (restart) moveTo(authHref('/login', next, { error: restart }), 'replace');
      else if (res.data?.withdrawal) moveTo(authHref('/login/withdrawal', next), 'replace');
      else moveTo(safeNext(next), 'enter');
      return;
    }
    setPending(false);
    fail(res.message ?? '연결하지 못했습니다. 다시 시도해 주세요.');
  }

  return (
    <AuthFrame title="카카오 계정 연결" lead="같은 이메일로 가입한 Attacca 계정이 있습니다. 비밀번호를 확인하면 다음부터 카카오로도 로그인할 수 있습니다.">
      <form ref={formRef} onSubmit={onSubmit} noValidate className="flex flex-col gap-5">
        <Field label="Attacca 비밀번호" error={error ?? undefined}>
          <input data-field="password" type="password" value={password} readOnly={pending} onChange={(e) => setPassword(e.target.value)}
            autoComplete="current-password" aria-required className={INPUT_CLASS} />
        </Field>
        <Button type="submit" loading={pending} className="min-h-12">연결하고 로그인</Button>
      </form>
      <p className="mt-2 text-sm">
        <Link href={authHref('/password-reset', next)} className="inline-flex min-h-11 items-center font-semibold underline underline-offset-4">비밀번호를 잊으셨나요?</Link>
      </p>
      <p className="text-sm">
        <Link href={authHref('/login', next)} className="inline-flex min-h-11 items-center font-semibold underline underline-offset-4">연결하지 않고 돌아가기</Link>
      </p>
    </AuthFrame>
  );
}
