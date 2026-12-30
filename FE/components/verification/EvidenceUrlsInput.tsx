import { useEffect, useId, useRef } from 'react';
import { INPUT_CLASS } from '@/components/ui/Field';

const MAX_URLS = 10;

type EvidenceUrlsInputProps = {
  urls: string[];
  /** 잘못된 링크의 순서와 이유. */
  error?: { index?: number; message: string };
  onChange: (urls: string[]) => void;
};

export function EvidenceUrlsInput({ urls, error, onChange }: EvidenceUrlsInputProps) {
  const id = useId();
  const rootRef = useRef<HTMLDivElement | null>(null);
  // 칸을 더하거나 지우면 다음에 쓸 칸으로 초점을 옮긴다. 누른 버튼이 사라져 초점을 잃지 않게 한다.
  const focusAt = useRef<number | null>(null);

  useEffect(() => {
    if (focusAt.current === null) return;
    const inputs = rootRef.current?.querySelectorAll('input');
    const target = inputs?.[Math.min(focusAt.current, inputs.length - 1)] ?? rootRef.current?.querySelector<HTMLElement>('[data-add]');
    focusAt.current = null;
    target?.focus();
  }, [urls.length]);

  function add() {
    focusAt.current = urls.length;
    onChange([...urls, '']);
  }
  function removeAt(index: number) {
    focusAt.current = index;
    onChange(urls.filter((_, i) => i !== index));
  }

  return (
    <div ref={rootRef} role="group" aria-labelledby={`${id}-label`} aria-describedby={`${id}-hint`}>
      <p id={`${id}-label`} className="font-semibold">활동 링크 <span className="font-normal text-ink-muted">(선택, 최대 {MAX_URLS}개)</span></p>
      <p id={`${id}-hint`} className="mb-2 mt-1 text-[13px] text-ink-muted">연주 영상, 공연 안내, 소속 단체 소개처럼 활동을 확인할 수 있는 주소를 적어 주세요. 본인이 글을 올릴 수 있는 계정도 함께 적어 주세요. 신청한 뒤 그 계정에 확인 코드를 올립니다.</p>
      <div className="flex flex-col gap-2">
        {urls.map((url, index) => {
          const wrong = error?.index === index;
          return (
            <div key={index}>
              <div className="flex gap-2">
                <input aria-label={`활동 링크 ${index + 1}`} data-field={`evidence-${index}`} type="url" inputMode="url" autoComplete="off" placeholder="https://"
                  value={url} onChange={(event) => onChange(urls.map((item, i) => (i === index ? event.target.value : item)))}
                  aria-invalid={wrong || undefined} aria-describedby={wrong ? `${id}-error` : undefined} className={INPUT_CLASS} />
                <button type="button" aria-label={`활동 링크 ${index + 1} 삭제`} onClick={() => removeAt(index)}
                  className="min-h-11 shrink-0 rounded-lg px-3 text-sm text-ink-muted">삭제</button>
              </div>
              {wrong && <p id={`${id}-error`} role="alert" className="mt-1 text-sm text-danger">{error.message}</p>}
            </div>
          );
        })}
      </div>
      {error && error.index === undefined && <p role="alert" className="mt-1 text-sm text-danger">{error.message}</p>}
      <button type="button" data-add onClick={add} disabled={urls.length >= MAX_URLS}
        className="mt-1 min-h-11 rounded-lg text-sm font-semibold text-brand disabled:opacity-50">+ 링크 추가</button>
    </div>
  );
}
