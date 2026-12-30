'use client';

import { useState } from 'react';
import { FileList } from '@/components/files/FileList';
import { PhotoViewer } from '@/components/files/PhotoViewer';
import { splitAttachments } from '@/lib/attachments/split';
import type { AttachmentFile } from '@/lib/feed/types';

/** 구인 공고의 첨부. 사진은 미리 보여주고, 나머지는 파일 목록으로 보여준다. */
export function AttachmentList({ attachments }: { attachments?: AttachmentFile[] }) {
  const [viewing, setViewing] = useState<number | null>(null);
  const { photos, files } = splitAttachments(attachments);
  if (photos.length + files.length === 0) return null;

  return (
    <section aria-labelledby="attachments-title" className="mt-4 border-t border-line pt-3">
      <h2 id="attachments-title" className="mb-2 text-sm font-medium text-ink-muted">첨부 파일</h2>
      {photos.length > 0 && (
        <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
          {photos.map((photo, i) => (
            <button key={photo.id} type="button" aria-label={`${photo.originalName} 크게 보기`} onClick={() => setViewing(i)}
              className="overflow-hidden rounded-lg border border-line bg-surface-muted">
              <img src={photo.url} alt={photo.originalName} className="aspect-[4/3] w-full object-cover" />
            </button>
          ))}
        </div>
      )}
      <FileList files={files} />
      {viewing !== null && (
        <PhotoViewer photos={photos.map((p) => ({ id: p.id, url: p.url, label: p.originalName }))}
          index={viewing} onMove={setViewing} onClose={() => setViewing(null)} />
      )}
    </section>
  );
}
