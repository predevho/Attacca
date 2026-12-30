'use client';

import { useEffect, useRef, useState } from 'react';
import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import { postBff } from '@/lib/api';
import type { EmailPurpose } from '@/lib/auth/emailPurpose';
import { emailError } from '@/lib/auth/signupValidation';

/** 확인을 마친 이메일. `ticketId`는 가입이나 재설정을 낼 때 함께 보낸다. */
export type VerifiedEmail = { email: string; ticketId: string };

type EmailVerificationProps = {
  purpose: EmailPurpose;
  onVerified: (verified: VerifiedEmail) => void;
  /** 처음부터 다시 하게 된 이유. */
  notice?: string | null;
};

const RESEND_SECONDS = 60;

/** 이메일을 쓰고, 메일로 받은 여섯 자리 코드를 넣는 두 단계. 가입한 이메일인지는 알려 주지 않는다. */
export function EmailVerification({ purpose, onVerified, notice = null }: EmailVerificationProps) {
  const inputRef = useRef<HTMLInputElement | null>(null);
  const [email, setEmail] = useState('');
  const [sentTo, setSentTo] = useState<string | null>(null);
  const lastSentTo = useRef<string | null>(null);
  const [code, setCode] = useState('');
  const [error, setError] = useState<string | null>(notice);
  const [status, setStatus] = useState('');
  const [pending, setPending] = useState<'send' | 'verify' | null>(null);
  const [waitSeconds, setWaitSeconds] = useState(0);

  useEffect(() => {
    if (waitSeconds <= 0) return;
    const timer = setTimeout(() => setWaitSeconds((left) => left - 1), 1000);
    return () => clearTimeout(timer);
  }, [waitSeconds]);

  // 단계가 바뀌면 새로 나온 칸에서 바로 쓸 수 있게 한다. 처음 연 화면에서는 옮기지 않는다.
  const shownStep = useRef(sentTo);
  useEffect(() => {
    if (shownStep.current === sentTo) return;
    shownStep.current = sentTo;
    inputRef.current?.focus();
  }, [sentTo]);

  function fail(message: string) {
    setError(message);
    inputRef.current?.focus();
  }

  async function send(to: string) {
    setPending('send');
    setError(null);
    setStatus('');
    const res = await postBff<{ resendAfter?: number }>('/api/bff/email-codes', { email: to, purpose });
    setPending(null);
    if (!res.ok) { fail(res.message ?? '메일을 보내지 못했습니다. 다시 시도해 주세요.'); return; }
    if (sentTo === to) setStatus('코드를 다시 보냈습니다. 앞서 받은 코드는 쓸 수 없습니다.');
    lastSentTo.current = to;
    setSentTo(to);
    setCode('');
    setWaitSeconds(res.data?.resendAfter ?? RESEND_SECONDS);
  }

  function onSubmitEmail(event: React.FormEvent) {
    event.preventDefault();
    if (pending) return;
    const to = email.trim();
    const invalid = emailError(to);
    if (invalid) { fail(invalid); return; }
    // 방금 보낸 주소를 다시 썼으면 받은 코드를 그대로 쓴다. 서버도 간격이 지나야 다시 보낸다.
    if (to === lastSentTo.current && waitSeconds > 0) { setError(null); setSentTo(to); return; }
    void send(to);
  }

  async function onSubmitCode(event: React.FormEvent) {
    event.preventDefault();
    if (pending || !sentTo) return;
    if (!/^\d{6}$/.test(code)) { fail('메일로 받은 여섯 자리 숫자를 입력해 주세요.'); return; }
    setPending('verify');
    setError(null);
    const res = await postBff<{ ticketId: string }>('/api/bff/email-codes/verify', { email: sentTo, purpose, code });
    setPending(null);
    if (!res.ok || !res.data) { fail(res.message ?? '코드를 확인하지 못했습니다. 다시 시도해 주세요.'); return; }
    onVerified({ email: sentTo, ticketId: res.data.ticketId });
  }

  if (!sentTo) {
    return (
      <form onSubmit={onSubmitEmail} noValidate className="flex flex-col gap-5">
        <Field label="이메일" hint="이 주소로 여섯 자리 코드를 보냅니다." error={error ?? undefined}>
          <input ref={inputRef} type="email" value={email} readOnly={pending !== null} onChange={(e) => setEmail(e.target.value)}
            autoComplete="email" aria-required className={INPUT_CLASS} />
        </Field>
        <Button type="submit" loading={pending === 'send'} className="min-h-12">코드 받기</Button>
      </form>
    );
  }
  return (
    <form onSubmit={onSubmitCode} noValidate className="flex flex-col gap-5">
      <p><strong className="break-all">{sentTo}</strong>로 메일을 보냈습니다. <span className="text-ink-muted">몇 분이 지나도 오지 않으면 스팸함을 확인해 주세요.</span></p>
      <Field label="여섯 자리 코드" hint="10분 동안 쓸 수 있습니다." error={error ?? undefined}>
        <input ref={inputRef} value={code} readOnly={pending === 'verify'} onChange={(e) => setCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
          inputMode="numeric" autoComplete="one-time-code" aria-required className={`${INPUT_CLASS} text-xl tracking-[0.4em]`} />
      </Field>
      <Button type="submit" loading={pending === 'verify'} disabled={pending !== null} className="min-h-12">확인</Button>
      <p role="status" className="text-sm text-success empty:hidden">{status}</p>
      <div className="flex flex-wrap justify-between gap-x-4">
        <button type="button" disabled={waitSeconds > 0 || pending !== null} onClick={() => void send(sentTo)}
          className="min-h-11 text-sm font-semibold underline underline-offset-4 disabled:text-ink-muted disabled:no-underline">
          {waitSeconds > 0 ? `${waitSeconds}초 뒤에 다시 보내기` : '코드 다시 보내기'}
        </button>
        <button type="button" disabled={pending !== null} onClick={() => { setSentTo(null); setCode(''); setError(null); setStatus(''); }}
          className="min-h-11 text-sm font-semibold underline underline-offset-4">이메일 바꾸기</button>
      </div>
    </form>
  );
}
