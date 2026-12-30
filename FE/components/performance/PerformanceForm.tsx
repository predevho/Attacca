'use client';

import { useRef, useState } from 'react';
import Link from 'next/link';
import { PosterPicker } from '@/components/performance/PosterPicker';
import { Button } from '@/components/ui/Button';
import { Field, INPUT_CLASS } from '@/components/ui/Field';
import type { BffResult } from '@/lib/api';
import { validatePerformance, type PerformanceError } from '@/lib/performance/logic';
import type { Performance, PerformanceFormValues } from '@/lib/performance/types';
import { usePerformanceSave } from '@/lib/performance/usePerformanceSave';

const EMPTY: PerformanceFormValues = {
  title: '', description: '', performedAt: '', venue: '', program: '', ticketInfo: '', ticketUrl: '',
};

type PerformanceFormProps = {
  /** 이 화면을 연 회원. 다른 탭에서 계정이 바뀌었으면 저장하지 않는다. */
  account: number;
  initial?: Partial<PerformanceFormValues>;
  posterUrl?: string | null;
  submitLabel: string;
  /** 글을 저장하는 요청. 등록은 POST, 수정은 PUT이다. */
  saveBody: (values: PerformanceFormValues) => Promise<BffResult<Performance>>;
};

/** 공연 등록과 수정이 함께 쓰는 폼. */
export function PerformanceForm({ account, initial, posterUrl, submitLabel, saveBody }: PerformanceFormProps) {
  const [v, setV] = useState<PerformanceFormValues>({ ...EMPTY, ...initial });
  const [poster, setPoster] = useState<File | null>(null);
  const [invalid, setInvalid] = useState<PerformanceError | null>(null);
  const formRef = useRef<HTMLFormElement | null>(null);
  const { submitting, error, savedId, save, uploadPoster } = usePerformanceSave(account, saveBody);

  function submit(event: React.FormEvent) {
    event.preventDefault();
    if (submitting) return;
    if (savedId !== null) {
      if (poster) void uploadPoster(savedId, poster);
      return;
    }
    const problem = validatePerformance(v);
    setInvalid(problem);
    if (problem) {
      formRef.current?.querySelector<HTMLElement>(`[data-field="${problem.field}"]`)?.focus();
      return;
    }
    void save({ ...v, ticketUrl: v.ticketUrl.trim() }, poster);
  }

  const bind = (field: keyof PerformanceFormValues) => ({
    'data-field': field,
    value: v[field],
    onChange: (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => {
      setV((cur) => ({ ...cur, [field]: e.target.value }));
      // 고치기 시작한 칸의 오류만 지운다.
      if (invalid?.field === field) setInvalid(null);
    },
  });
  const errorOf = (field: keyof PerformanceFormValues) => (invalid?.field === field ? invalid.message : undefined);
  const saved = savedId !== null;
  // 새로 올리는 공연에는 이전 일정이 없다.
  const rescheduled = initial !== undefined
    && (v.performedAt !== initial.performedAt || v.venue.trim() !== initial.venue?.trim());

  return (
    <form ref={formRef} onSubmit={submit} noValidate className="pb-8">
      <fieldset disabled={submitting} className="flex min-w-0 flex-col gap-6">
        {saved && <p role="status" className="font-semibold">공연 내용은 저장했습니다. 포스터만 올리지 못했습니다.</p>}
        {/* 글이 저장된 뒤에도 같은 자리에 두어야 고른 포스터가 남는다. */}
        <PosterPicker currentUrl={posterUrl} onChange={setPoster} />

        {!saved && (
          <>
            <Field label="공연명" error={errorOf('title')}>
              <input {...bind('title')} aria-required maxLength={100} className={INPUT_CLASS} />
            </Field>
            <div className="grid gap-6 sm:grid-cols-2">
              <Field label="공연 일시" error={errorOf('performedAt')}>
                <input {...bind('performedAt')} type="datetime-local" aria-required className={INPUT_CLASS} />
              </Field>
              <Field label="장소" error={errorOf('venue')}>
                <input {...bind('venue')} aria-required maxLength={200} className={INPUT_CLASS} />
              </Field>
              <Field label="관람료" optional error={errorOf('ticketInfo')} hint="예: 전석 3만 원, 무료">
                <input {...bind('ticketInfo')} maxLength={200} className={INPUT_CLASS} />
              </Field>
              <Field label="예매·안내 링크" optional error={errorOf('ticketUrl')}>
                <input {...bind('ticketUrl')} type="url" maxLength={500} placeholder="https://" className={INPUT_CLASS} />
              </Field>
            </div>
            {rescheduled && <p role="status" className="rounded-lg bg-surface-muted p-3 text-sm">일시나 장소를 바꾸면 공연 화면에 바뀌기 전 일정이 함께 보입니다.</p>}
            <Field label="프로그램" optional error={errorOf('program')} hint="곡마다 줄을 바꿔 적으면 그대로 보입니다.">
              <textarea {...bind('program')} maxLength={2000} className={`${INPUT_CLASS} h-40`} />
            </Field>
            <Field label="소개" optional error={errorOf('description')}>
              <textarea {...bind('description')} maxLength={2000} className={`${INPUT_CLASS} h-40`} />
            </Field>
          </>
        )}

        <div>
          {error && <p role="alert" className="mb-2 text-sm text-danger">{error}</p>}
          {saved ? (
            <div className="flex gap-2">
              <Button type="submit" loading={submitting} disabled={!poster} className="min-h-12 flex-1">{submitting ? '포스터 올리는 중' : '포스터 다시 올리기'}</Button>
              <Link href={`/performances/${savedId}`} className="inline-flex min-h-12 items-center rounded-lg border border-line px-5 text-sm">공연 보기</Link>
            </div>
          ) : (
            <Button type="submit" loading={submitting} className="min-h-12 w-full">{submitting ? `${submitLabel} 처리 중` : submitLabel}</Button>
          )}
        </div>
      </fieldset>
    </form>
  );
}
