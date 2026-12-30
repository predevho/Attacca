'use client';

import { useRef, useState } from 'react';
import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import { focusField } from '@/lib/focusField';
import { validateGrant, type GrantError } from '@/lib/verification/logic';
import type { GrantFormValues } from '@/lib/verification/types';

const EMPTY: GrantFormValues = { memberId: '', checkedEvidence: '', reason: '' };

type GrantFormProps = {
  busy: boolean;
  /** 지정했으면 true. 양식을 비운다. */
  onGrant: (values: GrantFormValues) => Promise<boolean>;
};

/** 코드를 올릴 계정이 없는 회원을 다른 방법으로 확인하고 바로 인증한다. */
export function GrantForm({ busy, onGrant }: GrantFormProps) {
  const formRef = useRef<HTMLFormElement | null>(null);
  const [values, setValues] = useState(EMPTY);
  const [error, setError] = useState<GrantError | null>(null);
  const errorOf = (field: keyof GrantFormValues) => (error?.field === field ? error.message : undefined);
  const bind = (field: keyof GrantFormValues) => ({
    'data-field': field, value: values[field], readOnly: busy,
    onChange: (event: React.ChangeEvent<HTMLInputElement>) => { setValues({ ...values, [field]: event.target.value }); setError(null); },
  });

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    if (busy) return;
    const invalid = validateGrant(values);
    setError(invalid);
    if (invalid) focusField(formRef.current, invalid.field);
    else if (await onGrant(values)) setValues(EMPTY);
  }

  return (
    <details className="border-y border-line py-2">
      <summary className="flex min-h-11 cursor-pointer items-center font-semibold">신청 없이 직접 지정</summary>
      <form ref={formRef} onSubmit={submit} noValidate className="flex max-w-lg flex-col gap-4 pb-4 pt-2">
        <p className="text-sm text-ink-muted">코드를 올릴 계정이 없는 회원을 소속 단체의 공식 이메일 등으로 확인했을 때 씁니다. 심사 중인 신청이 있으면 먼저 거절해야 합니다.</p>
        <Field label="회원 번호" error={errorOf('memberId')}><input inputMode="numeric" autoComplete="off" aria-required {...bind('memberId')} className={INPUT_CLASS} /></Field>
        <Field label="확인한 내용" hint="무엇으로 본인임을 확인했는지 적어 주세요. 회원에게는 보이지 않습니다." error={errorOf('checkedEvidence')}><input maxLength={500} aria-required {...bind('checkedEvidence')} className={INPUT_CLASS} /></Field>
        <Field label="회원에게 남길 말" optional error={errorOf('reason')}><input maxLength={500} {...bind('reason')} className={INPUT_CLASS} /></Field>
        <div><Button type="submit" loading={busy} className="min-h-11 px-4">인증 연주자로 지정</Button></div>
      </form>
    </details>
  );
}
