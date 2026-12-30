import type { Consents } from '@/lib/auth/signupValidation';

const ITEMS = [
  { key: 'agreedTerms', href: '/terms', label: '이용약관' },
  { key: 'agreedPrivacy', href: '/privacy', label: '개인정보 수집·이용' },
] as const;

type ConsentFieldsProps = {
  values: Consents;
  errors: Partial<Record<keyof Consents, string>>;
  onChange: (key: keyof Consents, agreed: boolean) => void;
};

/** 필수 동의 두 가지. 내용을 읽으러 가도 입력하던 것이 남도록 새 창으로 연다. */
export function ConsentFields({ values, errors, onChange }: ConsentFieldsProps) {
  return (
    <fieldset className="min-w-0 border-t border-line pt-3">
      <legend className="sr-only">약관 동의</legend>
      {ITEMS.map(({ key, href, label }) => (
        <div key={key}>
          <div className="flex min-h-11 items-center justify-between gap-3">
            <label className="flex min-h-11 flex-1 cursor-pointer items-center gap-3">
              <input type="checkbox" data-field={key} checked={values[key]} aria-required
                onChange={(event) => onChange(key, event.target.checked)}
                aria-invalid={errors[key] ? true : undefined}
                aria-describedby={errors[key] ? `${key}-error` : undefined}
                className="size-5 shrink-0 accent-ink" />
              {label} 동의 (필수)
            </label>
            <a href={href} target="_blank" rel="noreferrer" aria-label={`${label} 보기 (새 창)`}
              className="inline-flex min-h-11 items-center px-2 text-sm text-ink-muted underline underline-offset-4">보기</a>
          </div>
          {errors[key] && <p id={`${key}-error`} role="alert" className="pb-1 text-sm text-danger">{errors[key]}</p>}
        </div>
      ))}
    </fieldset>
  );
}
