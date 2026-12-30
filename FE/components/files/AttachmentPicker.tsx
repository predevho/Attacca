'use client';

import { useEffect, useId, useRef } from 'react';
import {
  MAX_ATTACHMENT_COUNT,
  type PendingAttachment,
} from '@/lib/attachments/useTemporaryAttachments';

function formatSize(size: number) {
  if (size < 1024 * 1024) return `${Math.ceil(size / 1024)}KB`;
  return `${(size / (1024 * 1024)).toFixed(1)}MB`;
}

/** 고른 사진 미리보기. 주소가 브라우저 메모리를 잡고 있으므로 사라질 때 돌려준다. */
function Thumbnail({ file }: { file: File }) {
  const imageRef = useRef<HTMLImageElement | null>(null);
  useEffect(() => {
    const url = URL.createObjectURL(file);
    if (imageRef.current) imageRef.current.src = url;
    return () => URL.revokeObjectURL(url);
  }, [file]);
  return <img ref={imageRef} alt="" className="size-12 shrink-0 rounded bg-surface-muted object-cover" />;
}

export function AttachmentPicker({
  items,
  existingCount = 0,
  error,
  disabled,
  onAdd,
  onRemove,
  onRetry,
}: {
  items: PendingAttachment[];
  /** 글에 이미 붙어 있는 파일 수. 합쳐서 최대 개수를 센다. */
  existingCount?: number;
  error: string | null;
  disabled: boolean;
  onAdd: (files: File[]) => void;
  onRemove: (clientId: string) => void;
  onRetry: (clientId: string) => Promise<unknown>;
}) {
  const descriptionId = useId();
  const errorId = useId();
  const total = existingCount + items.length;

  return (
    <div className="flex flex-col gap-2 text-sm">
      <div className="flex items-center justify-between gap-3">
        <label htmlFor="attachment-files" className="font-medium text-ink-muted">첨부 파일</label>
        <span className="text-xs text-ink-faint">{total}/{MAX_ATTACHMENT_COUNT}</span>
      </div>
      <input
        id="attachment-files"
        type="file"
        multiple
        accept=".jpg,.jpeg,.png,.webp,.pdf,image/jpeg,image/png,image/webp,application/pdf"
        disabled={disabled || total >= MAX_ATTACHMENT_COUNT}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? `${descriptionId} ${errorId}` : descriptionId}
        onChange={(event) => {
          onAdd(Array.from(event.target.files ?? []));
          event.target.value = '';
        }}
        className="block w-full text-sm text-transparent file:mr-3 file:min-h-11 file:rounded-lg file:border file:border-solid file:border-line file:bg-surface file:px-4 file:text-sm file:text-ink disabled:cursor-not-allowed disabled:opacity-50"
      />
      <p id={descriptionId} className="text-xs text-ink-faint">JPG, PNG, WebP, PDF · 파일당 10MB · 최대 5개{existingCount > 0 && ` (이미 첨부한 ${existingCount}개 포함)`}</p>
      {error && <p id={errorId} role="alert" className="text-xs text-danger">{error}</p>}
      {items.length > 0 && (
        <ul aria-label="선택한 첨부 파일" className="divide-y divide-line rounded-lg border border-line">
          {items.map((item) => (
            <li key={item.clientId} className="flex items-center gap-3 px-3 py-2">
              {item.file.type.startsWith('image/') && <Thumbnail file={item.file} />}
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm">{item.file.name}</p>
                <p className={item.status === 'failed' ? 'text-xs text-danger' : 'text-xs text-ink-faint'}>
                  {item.status === 'uploading'
                    ? '업로드 중...'
                    : item.status === 'failed'
                      ? item.error ?? '파일 업로드에 실패했습니다.'
                      : formatSize(item.file.size)}
                </p>
              </div>
              {item.status === 'failed' && (
                <button
                  type="button"
                  onClick={() => void onRetry(item.clientId)}
                  disabled={disabled}
                  className="min-h-11 shrink-0 rounded-lg px-2 text-sm font-semibold text-danger disabled:cursor-not-allowed disabled:opacity-50"
                >
                  다시 시도
                </button>
              )}
              <button
                type="button"
                onClick={() => onRemove(item.clientId)}
                disabled={disabled}
                aria-label={`${item.file.name} 제거`}
                className="min-h-11 shrink-0 rounded-lg px-2 text-sm text-ink-muted disabled:opacity-50"
              >
                제거
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
