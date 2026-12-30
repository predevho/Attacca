'use client';

import { useId, useRef, useState } from 'react';
import { AttachmentPicker } from '@/components/files/AttachmentPicker';
import { InstrumentPicker } from '@/components/recruitment/InstrumentPicker';
import { RegionSelect } from '@/components/recruitment/RegionSelect';
import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import { MAX_ATTACHMENT_COUNT, useTemporaryAttachments } from '@/lib/attachments/useTemporaryAttachments';
import { PAY_TYPES } from '@/lib/recruitment/conditions';
import { labelOf, sortParts } from '@/lib/recruitment/instruments';
import { validatePosting, type PostingError } from '@/lib/recruitment/logic';
import type { InstrumentOption, PartFormValue, PostingFormValues, PostingRegion, RegionOption } from '@/lib/recruitment/types';

const EMPTY: PostingFormValues = {
  title: '', description: '', parts: [], region: '', location: '', payType: '', fee: '', deadline: '',
};

type TextField = Exclude<keyof PostingFormValues, 'parts' | 'region' | 'payType'>;

const REGION_FIELD = { 'data-field': 'region', 'aria-label': '시·도', 'aria-required': true };

/** 고른 파트 하나의 모집 인원 칸. */
function HeadcountRow({ part, name, hintId, error, onChange }: {
  part: PartFormValue; name: string; hintId: string; error?: string; onChange: (headcount: string) => void;
}) {
  const id = useId();
  return (
    <li className="py-2">
      <div className="flex items-center justify-between gap-3">
        <label htmlFor={id} className="min-w-0">{name}<span className="sr-only"> 모집 인원</span></label>
        <span className="flex shrink-0 items-center gap-2">
          <input
            id={id}
            data-headcount={part.instrument}
            value={part.headcount}
            onChange={(e) => onChange(e.target.value)}
            inputMode="numeric"
            autoComplete="off"
            maxLength={3}
            placeholder="미정"
            aria-invalid={error ? true : undefined}
            aria-describedby={`${hintId}${error ? ` ${id}-error` : ''}`}
            className={`${INPUT_CLASS} w-20! text-right tabular-nums`}
          />
          명
        </span>
      </div>
      {error && <p id={`${id}-error`} role="alert" className="mt-1 text-right text-sm text-danger">{error}</p>}
    </li>
  );
}

type PostingFormProps = {
  /** 화면을 연 회원. 첨부를 이 회원의 이름으로 올린다. */
  account: number;
  options: InstrumentOption[];
  regions: RegionOption[];
  /** 지역 목록을 못 불러왔을 때만 넘긴다. */
  onRetryRegions?: () => void;
  /** 수정할 공고의 지금 지역. 그사이 폐지됐어도 이름을 보여준다. */
  currentRegion?: PostingRegion | null;
  /** 악기 목록을 못 불러왔을 때만 넘긴다. 파트를 고를 수 없으면 공고를 올릴 수 없다. */
  onRetryOptions?: () => void;
  initial?: Partial<PostingFormValues>;
  /** 수정할 공고에 이미 붙어 있는 첨부 수. */
  existingAttachments?: number;
  submitting: boolean;
  submitLabel: string;
  /** 서버가 거절한 이유. 누른 버튼 바로 위에 보여준다. */
  submitError?: string | null;
  onSubmit: (v: PostingFormValues, attachmentIds: number[]) => void | Promise<void>;
};

export function PostingForm({ account, options, regions, onRetryRegions, currentRegion, onRetryOptions, initial, existingAttachments = 0, submitting, submitLabel, submitError, onSubmit }: PostingFormProps) {
  const [v, setV] = useState<PostingFormValues>({ ...EMPTY, ...initial });
  const [error, setError] = useState<PostingError | null>(null);
  const attachments = useTemporaryAttachments(account, Math.max(0, MAX_ATTACHMENT_COUNT - existingAttachments));
  // 첨부를 올리기 시작해 서버 답이 올 때까지. 그사이 고친 내용은 저장되지 않으므로 입력을 잠근다.
  const [sending, setSending] = useState(false);
  const formRef = useRef<HTMLFormElement | null>(null);
  const id = useId();
  const busy = submitting || sending || attachments.uploading;

  function change(next: Partial<PostingFormValues>) {
    setV((cur) => ({ ...cur, ...next }));
    // 고치기 시작한 칸의 오류만 지운다.
    if (error && error.field in next) setError(null);
  }

  function toggleInstrument(code: string) {
    const chosen = v.parts.some((p) => p.instrument === code);
    changeParts(code, chosen ? v.parts.filter((p) => p.instrument !== code) : [...v.parts, { instrument: code, headcount: '' }]);
  }

  /** 파트를 넣고 빼거나 인원을 고친다. 다른 파트에 남은 인원 오류는 지우지 않는다. */
  function changeParts(code: string, parts: PartFormValue[]) {
    setV((cur) => ({ ...cur, parts }));
    if (error?.field === 'parts' && (error.instrument ?? code) === code) setError(null);
  }

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    if (busy) return;
    const invalid = validatePosting(v);
    setError(invalid);
    if (invalid) {
      const target = invalid.instrument ? `[data-headcount="${invalid.instrument}"]` : `[data-field="${invalid.field}"]`;
      formRef.current?.querySelector<HTMLElement>(target)?.focus();
      return;
    }
    setSending(true);
    const upload = await attachments.upload();
    if (upload.ok) await onSubmit(v, upload.attachmentIds);
    setSending(false);
  }

  const bind = (field: TextField) => ({
    'data-field': field,
    value: v[field],
    onChange: (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => change({ [field]: e.target.value }),
  });
  const errorOf = (field: keyof PostingFormValues) => (error?.field === field && !error.instrument ? error.message : undefined);
  const [regionError, payError] = [errorOf('region'), errorOf('payType')];
  const headcountErrorOf = (code: string) => (error?.instrument === code ? error.message : undefined);

  return (
    <form ref={formRef} onSubmit={submit} noValidate className="pb-8">
      <fieldset disabled={busy} className="flex min-w-0 flex-col gap-6">
      <p className="rounded-lg bg-surface-muted px-4 py-3 text-sm leading-relaxed">
        공고와 첨부 파일은 로그인하지 않은 사람도 볼 수 있습니다. 연락처나 집 주소는 적지 마세요.
      </p>
      <Field label="제목" error={errorOf('title')}>
        <input {...bind('title')} aria-required maxLength={100} className={INPUT_CLASS} />
      </Field>

      <div
        role="group"
        aria-labelledby={`${id}-parts`}
        aria-describedby={errorOf('parts') ? `${id}-parts-error` : undefined}
        data-field="parts"
        tabIndex={-1}
      >
        <p id={`${id}-parts`} className="mb-2 font-semibold">모집 파트</p>
        {onRetryOptions ? (
          <p role="alert" className="flex flex-wrap items-center gap-x-3 text-sm text-ink-muted">
            파트 목록을 불러오지 못했습니다.
            <button type="button" onClick={onRetryOptions} className="min-h-11 font-semibold text-brand">다시 시도</button>
          </p>
        ) : (
          <InstrumentPicker options={options} selected={v.parts.map((p) => p.instrument)} onToggle={toggleInstrument} />
        )}
        {errorOf('parts') && <p id={`${id}-parts-error`} role="alert" className="mt-1 text-sm text-danger">{errorOf('parts')}</p>}
        {v.parts.length > 0 && (
          <div className="mt-4">
            <p id={`${id}-headcount-hint`} className="text-[13px] text-ink-muted">파트마다 모집 인원을 적어 주세요. 정하지 않았으면 비워 둡니다.</p>
            <ul className="mt-2 divide-y divide-line border-y border-line">
              {sortParts(v.parts, options).map((part) => (
                <HeadcountRow
                  key={part.instrument}
                  part={part}
                  name={labelOf(part.instrument, options)}
                  hintId={`${id}-headcount-hint`}
                  error={headcountErrorOf(part.instrument)}
                  onChange={(headcount) => changeParts(part.instrument, v.parts.map((p) => (p.instrument === part.instrument ? { ...p, headcount } : p)))}
                />
              ))}
            </ul>
          </div>
        )}
      </div>

      <div>
        <p id={`${id}-region`} className="mb-2 font-semibold">활동 지역</p>
        {onRetryRegions ? (
          <p role="alert" className="flex flex-wrap items-center gap-x-3 text-sm text-ink-muted">
            지역 목록을 불러오지 못했습니다.
            <button type="button" onClick={onRetryRegions} className="min-h-11 font-semibold text-brand">다시 시도</button>
          </p>
        ) : (
          <div className="grid gap-2 sm:grid-cols-2">
            <RegionSelect
              regions={regions}
              value={v.region}
              current={currentRegion}
              onChange={(region) => change({ region })}
              emptyLabel="지역 선택"
              className={INPUT_CLASS}
              firstProps={{ ...REGION_FIELD, 'aria-invalid': regionError ? true : undefined, 'aria-describedby': regionError && `${id}-region-error` }}
            />
          </div>
        )}
        {regionError && <p id={`${id}-region-error`} role="alert" className="mt-1 text-sm text-danger">{regionError}</p>}
      </div>
      <Field label="자세한 위치" optional error={errorOf('location')} hint="예: 예술의전당 근처 연습실. 집 주소는 적지 마세요.">
        <input {...bind('location')} maxLength={200} className={INPUT_CLASS} />
      </Field>

      <fieldset aria-describedby={payError && `${id}-pay-error`} className="min-w-0">
        <legend className="mb-2 font-semibold">보수</legend>
        <div className="flex gap-2">
          {PAY_TYPES.map((pay, index) => (
            <label key={pay.value} className={`flex min-h-11 flex-1 cursor-pointer items-center justify-center gap-2 rounded-lg border px-3 ${v.payType === pay.value ? 'border-ink font-semibold' : 'border-line'}`}>
              <input
                type="radio"
                name={`${id}-pay`}
                value={pay.value}
                checked={v.payType === pay.value}
                onChange={() => change({ payType: pay.value })}
                data-field={index === 0 ? 'payType' : undefined}
                className="size-5 shrink-0 accent-ink"
              />
              {pay.label}
            </label>
          ))}
        </div>
        {payError && <p id={`${id}-pay-error`} role="alert" className="mt-1 text-sm text-danger">{payError}</p>}
      </fieldset>

      <div className="grid gap-6 sm:grid-cols-2">
        <Field label="금액과 조건" optional error={errorOf('fee')} hint="예: 회당 7만 원, 리허설 포함">
          <input {...bind('fee')} maxLength={200} className={INPUT_CLASS} />
        </Field>
        <Field label="마감" optional hint="비워 두면 상시 모집으로 올라갑니다.">
          <input {...bind('deadline')} type="datetime-local" className={INPUT_CLASS} />
        </Field>
      </div>

      <Field label="설명" optional error={errorOf('description')} hint="연습 일정, 곡목, 필요한 경력 등을 적어 주세요.">
        <textarea {...bind('description')} maxLength={2000} className={`${INPUT_CLASS} h-48`} />
      </Field>

      <AttachmentPicker
        items={attachments.items}
        existingCount={existingAttachments}
        error={attachments.error}
        disabled={busy}
        onAdd={attachments.addFiles}
        onRemove={attachments.remove}
        onRetry={attachments.retry}
      />

      <div>
        {submitError && <p role="alert" className="mb-2 text-sm text-danger">{submitError}</p>}
        <Button type="submit" loading={busy} className="min-h-12 w-full">{busy ? `${submitLabel} 처리 중` : submitLabel}</Button>
      </div>
      </fieldset>
    </form>
  );
}
