import { useEffect, useId, useRef } from 'react';
import { InstrumentPicker } from '@/components/recruitment/InstrumentPicker';
import { Button } from '@/components/ui/Button';
import { INPUT_CLASS } from '@/components/ui/Field';
import { LengthHint } from '@/components/ui/LengthHint';
import { SectionFailed } from '@/components/ui/SectionFailed';
import { MAX_INSTRUMENTS } from '@/features/profile/model/profile';
import type { InstrumentOption } from '@/lib/recruitment/types';

const MAX_BIO = 500;

type ProfileEditFormProps = {
  options: InstrumentOption[];
  /** 악기 목록을 못 불러왔을 때만 넘긴다. 그래도 소개는 고칠 수 있다. */
  onRetryOptions?: () => void;
  draft: { instruments: string[]; bio: string };
  error: string | null;
  saving: boolean;
  onToggleInstrument: (code: string) => void;
  onBioChange: (bio: string) => void;
  onSave: () => void;
  onCancel: () => void;
};

export function ProfileEditForm({ options, onRetryOptions, draft, error, saving, onToggleInstrument, onBioChange, onSave, onCancel }: ProfileEditFormProps) {
  const id = useId();
  const headingRef = useRef<HTMLHeadingElement | null>(null);
  useEffect(() => { headingRef.current?.focus(); }, []);

  return (
    <form noValidate onSubmit={(event) => { event.preventDefault(); onSave(); }}>
      <h2 ref={headingRef} tabIndex={-1} className="mb-5 text-lg font-bold outline-none">프로필 수정</h2>
      <fieldset disabled={saving} className="flex min-w-0 flex-col gap-6">
        <div role="group" aria-labelledby={`${id}-instruments`}>
          <p id={`${id}-instruments`} className="mb-2 font-semibold">악기 <span className="font-normal text-ink-muted">(최대 {MAX_INSTRUMENTS}개)</span></p>
          {onRetryOptions
            ? <SectionFailed what="악기 목록" onRetry={onRetryOptions} />
            : <InstrumentPicker options={options} selected={draft.instruments} onToggle={onToggleInstrument} />}
        </div>
        <div>
          <div className="mb-2 flex items-baseline justify-between">
            <label htmlFor={`${id}-bio`} className="font-semibold">소개</label>
            <LengthHint id={`${id}-bio-length`} length={draft.bio.length} max={MAX_BIO} />
          </div>
          <textarea id={`${id}-bio`} aria-describedby={`${id}-bio-length`} value={draft.bio} maxLength={MAX_BIO}
            onChange={(event) => onBioChange(event.target.value)} className={`${INPUT_CLASS} h-40`} />
        </div>
        {error && <p role="alert" className="text-sm text-danger">{error}</p>}
        <div className="flex gap-2">
          <Button type="submit" loading={saving} className="min-h-11 flex-1">저장</Button>
          <Button type="button" variant="secondary" onClick={onCancel} className="min-h-11 px-5">취소</Button>
        </div>
      </fieldset>
    </form>
  );
}
