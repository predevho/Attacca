'use client';

import { useRef, useState } from 'react';
import { EvidenceUrlsInput } from '@/components/verification/EvidenceUrlsInput';
import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import { focusField } from '@/lib/focusField';
import { validateApply, type ApplyError } from '@/lib/verification/logic';
import type { ApplyFormValues } from '@/lib/verification/types';

type ApplyFormProps = {
  /** 다시 신청할 때 앞서 낸 내용. 처음부터 다시 쓰지 않게 한다. */
  initial?: Omit<ApplyFormValues, 'agreedPublicProfile'>;
  submitting: boolean;
  submitLabel: string;
  /** 서버가 거절한 이유. 누른 버튼 바로 위에 보여준다. */
  submitError?: string | null;
  onSubmit: (v: ApplyFormValues) => void;
};

export function ApplyForm({ initial, submitting, submitLabel, submitError, onSubmit }: ApplyFormProps) {
  const formRef = useRef<HTMLFormElement | null>(null);
  const [values, setValues] = useState<ApplyFormValues>({
    statement: initial?.statement ?? '',
    evidenceUrls: initial?.evidenceUrls.length ? initial.evidenceUrls : [''],
    agreedPublicProfile: false,
  });
  const [error, setError] = useState<ApplyError | null>(null);

  function change(next: Partial<ApplyFormValues>) {
    setValues((current) => ({ ...current, ...next }));
    // 고치기 시작한 칸의 오류만 지운다.
    if (error && error.field in next) setError(null);
  }

  function submit(event: React.FormEvent) {
    event.preventDefault();
    if (submitting) return;
    const invalid = validateApply(values);
    setError(invalid);
    if (invalid) focusField(formRef.current, invalid.field === 'evidenceUrls' ? `evidence-${invalid.index ?? 0}` : invalid.field);
    else onSubmit(values);
  }

  const consentError = error?.field === 'agreedPublicProfile' ? error.message : null;

  return (
    <form ref={formRef} onSubmit={submit} noValidate>
      <fieldset disabled={submitting} className="flex min-w-0 flex-col gap-6">
        <Field label="지원 사유" hint="연주 경력과 지금 하는 활동을 적어 주세요. 1000자까지 쓸 수 있습니다." error={error?.field === 'statement' ? error.message : undefined}>
          <textarea data-field="statement" value={values.statement} maxLength={1000} aria-required
            onChange={(event) => change({ statement: event.target.value })} className={`${INPUT_CLASS} h-40`} />
        </Field>
        <EvidenceUrlsInput urls={values.evidenceUrls} error={error?.field === 'evidenceUrls' ? error : undefined}
          onChange={(evidenceUrls) => change({ evidenceUrls })} />
        <div className="border-t border-line pt-3">
          <label className="flex min-h-11 cursor-pointer items-center gap-3">
            <input type="checkbox" data-field="agreedPublicProfile" checked={values.agreedPublicProfile} aria-required
              onChange={(event) => change({ agreedPublicProfile: event.target.checked })}
              aria-invalid={consentError ? true : undefined}
              aria-describedby={consentError ? 'public-profile-about public-profile-error' : 'public-profile-about'}
              className="size-5 shrink-0 accent-ink" />
            프로필 공개 동의 (필수)
          </label>
          <p id="public-profile-about" className="pl-8 text-sm text-ink-muted">승인되면 사진, 악기, 소개가 로그인하지 않은 사람에게도 보입니다.</p>
          {consentError && <p id="public-profile-error" role="alert" className="mt-1 pl-8 text-sm text-danger">{consentError}</p>}
        </div>
        <div>
          {submitError && <p role="alert" className="mb-2 text-sm text-danger">{submitError}</p>}
          <Button type="submit" loading={submitting} className="min-h-12 w-full">{submitLabel}</Button>
        </div>
      </fieldset>
    </form>
  );
}
