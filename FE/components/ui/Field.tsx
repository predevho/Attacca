import { cloneElement, isValidElement, useId, type ReactElement, type ReactNode } from 'react';

/** 글자 입력칸 모양. 16px보다 작으면 iOS가 입력할 때 화면을 확대한다. */
export const INPUT_CLASS = 'min-h-11 w-full rounded-lg border border-line bg-surface px-3 py-2 text-base aria-invalid:border-danger';

type FieldProps = {
  label: string;
  /** 비워도 되는 칸이면 라벨 옆에 (선택)을 붙인다. */
  optional?: boolean;
  error?: string;
  hint?: string;
  children: ReactNode;
};

/** 라벨, 입력칸, 안내, 오류를 한 묶음으로 잇는다. 오류가 있어도 안내는 남긴다. */
export function Field({ label, optional = false, error, hint, children }: FieldProps) {
  const id = useId();
  const describedBy = [hint && `${id}-hint`, error && `${id}-error`].filter(Boolean).join(' ') || undefined;
  const input = isValidElement(children)
    ? cloneElement(children as ReactElement<Record<string, unknown>>, {
        id,
        'aria-invalid': error ? true : undefined,
        'aria-describedby': describedBy,
      })
    : children;
  return (
    <div className="flex min-w-0 flex-col">
      <label htmlFor={id} className="mb-2 font-semibold">
        {label}{optional && <span className="font-normal text-ink-muted"> (선택)</span>}
      </label>
      {input}
      {hint && <p id={`${id}-hint`} className="mt-1 text-[13px] text-ink-muted">{hint}</p>}
      {error && <p id={`${id}-error`} role="alert" className="mt-1 text-sm text-danger">{error}</p>}
    </div>
  );
}
