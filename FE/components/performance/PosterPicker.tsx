'use client';

import { useEffect, useId, useRef, useState } from 'react';
import { IMAGE_ACCEPT, imageProblem } from '@/lib/uploads/uploadFile';

type PosterPickerProps = {
  /** 이미 올라가 있는 포스터. */
  currentUrl?: string | null;
  onChange: (file: File | null) => void;
};

/** 포스터 고르기. 고르면 미리 보여주기만 하고, 저장할 때 함께 올라간다. */
export function PosterPicker({ currentUrl = null, onChange }: PosterPickerProps) {
  const id = useId();
  const [preview, setPreview] = useState<{ url: string; name: string } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const previewUrlRef = useRef<string | null>(null);

  // 미리보기 주소는 브라우저 메모리를 잡고 있으므로 바꾸거나 떠날 때 돌려준다.
  function show(file: File | null) {
    if (previewUrlRef.current) URL.revokeObjectURL(previewUrlRef.current);
    previewUrlRef.current = file ? URL.createObjectURL(file) : null;
    setPreview(file && previewUrlRef.current ? { url: previewUrlRef.current, name: file.name } : null);
    setError(null);
    onChange(file);
  }
  useEffect(() => () => { if (previewUrlRef.current) URL.revokeObjectURL(previewUrlRef.current); }, []);

  function pick(event: React.ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    event.target.value = ''; // 같은 파일을 다시 골라도 알아차리게 한다
    if (!file) return;
    // 잘못된 파일을 골라도 앞서 고른 포스터는 남긴다.
    const problem = imageProblem(file);
    if (problem) { setError(problem); return; }
    show(file);
  }

  const image = preview?.url ?? currentUrl;

  return (
    <div className="flex items-start gap-4">
      {image && <img src={image} alt={preview ? '고른 포스터 미리보기' : '지금 포스터'} className="max-h-44 w-28 shrink-0 rounded object-contain" />}
      <div className="min-w-0">
        <label htmlFor={id} className="font-semibold">포스터<span className="font-normal text-ink-muted"> (선택)</span></label>
        <p id={`${id}-hint`} className="mt-1 text-[13px] text-ink-muted">JPG, PNG, WebP · 10MB까지{currentUrl && ' · 저장해야 바뀝니다'}</p>
        <input
          id={id}
          type="file"
          accept={IMAGE_ACCEPT}
          onChange={pick}
          aria-invalid={error ? true : undefined}
          aria-describedby={error ? `${id}-hint ${id}-error` : `${id}-hint`}
          className="mt-2 block w-full text-sm text-transparent file:mr-3 file:min-h-11 file:rounded-lg file:border file:border-solid file:border-line file:bg-surface file:px-4 file:text-sm file:text-ink"
        />
        {preview && (
          <p className="mt-1 flex flex-wrap items-center gap-x-3 text-sm text-ink-muted">
            <span className="min-w-0 truncate">{preview.name}</span>
            <button type="button" onClick={() => show(null)} className="min-h-11 font-semibold text-brand">고르기 취소</button>
          </p>
        )}
        {error && <p id={`${id}-error`} role="alert" className="mt-1 text-sm text-danger">{error}</p>}
      </div>
    </div>
  );
}
