import type { AttachmentFile } from '@/lib/feed/types';

function formatSize(size: number) {
  if (size < 1024 * 1024) return `${Math.ceil(size / 1024)}KB`;
  return `${(size / (1024 * 1024)).toFixed(1)}MB`;
}

/** 사진이 아닌 첨부. 누르면 새 창에서 연다. */
export function FileList({ files }: { files: AttachmentFile[] }) {
  if (files.length === 0) return null;
  return (
    <ul aria-label="첨부 파일" className="mt-3 divide-y divide-line rounded-lg border border-line">
      {files.map((file) => (
        <li key={file.id}>
          <a href={file.url} target="_blank" rel="noreferrer" className="flex min-h-11 items-center justify-between gap-3 px-3 py-2 text-sm hover:bg-surface-muted">
            <span className="min-w-0 truncate">{file.originalName}<span className="sr-only"> (새 창)</span></span>
            <span className="shrink-0 text-xs text-ink-faint">{formatSize(file.size)}</span>
          </a>
        </li>
      ))}
    </ul>
  );
}
