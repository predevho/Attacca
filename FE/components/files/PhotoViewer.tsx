'use client';

import { useEffect, useRef } from 'react';

export type Photo = { id: number; url: string; label: string };

type PhotoViewerProps = {
  photos: Photo[];
  index: number;
  onMove: (index: number) => void;
  onClose: () => void;
};

const CONTROL = 'inline-flex min-h-11 min-w-11 items-center justify-center rounded-lg px-3 text-sm font-semibold aria-disabled:opacity-40';

/**
 * 사진 크게 보기. 기본 <dialog>를 쓰므로 초점 가두기, Esc 닫기, 닫은 뒤 누른 사진으로 초점 돌려주기는 브라우저가 한다.
 * 그래서 닫을 때는 화면에서 바로 빼지 않고 close()를 부른 뒤 close 사건에서 onClose를 부른다.
 */
export function PhotoViewer({ photos, index, onMove, onClose }: PhotoViewerProps) {
  const dialogRef = useRef<HTMLDialogElement | null>(null);
  const photo = photos[index];
  const many = photos.length > 1;

  useEffect(() => {
    const dialog = dialogRef.current;
    if (dialog && !dialog.open) dialog.showModal();
  }, []);

  const move = (step: number) => { if (photos[index + step]) onMove(index + step); };

  function onKeyDown(event: React.KeyboardEvent) {
    if (event.key === 'ArrowRight') move(1);
    if (event.key === 'ArrowLeft') move(-1);
  }

  return (
    <dialog
      ref={dialogRef}
      aria-label="사진 보기"
      onClose={onClose}
      onKeyDown={onKeyDown}
      // 사진이나 단추가 아닌 빈 곳을 누르면 닫는다.
      onClick={(event) => { if (!(event.target as Element).closest('img, button')) dialogRef.current?.close(); }}
      className="fixed inset-0 m-0 h-dvh max-h-none w-full max-w-none bg-scrim p-0 text-on-scrim"
    >
      <div className="flex h-full flex-col pb-[env(safe-area-inset-bottom)] pt-[env(safe-area-inset-top)]">
        <div className="flex items-center justify-between px-2">
          <p aria-live="polite" className="px-3 text-sm tabular-nums">{many && `${index + 1} / ${photos.length}`}</p>
          <button type="button" onClick={() => dialogRef.current?.close()} className={CONTROL}>닫기</button>
        </div>
        <div className="flex min-h-0 flex-1 items-center justify-center px-2">
          <img key={photo.id} src={photo.url} alt={photo.label} className="max-h-full max-w-full object-contain" />
        </div>
        {many && (
          <div className="flex justify-center gap-6 py-2">
            {/* disabled로 막으면 끝에 닿는 순간 초점을 잃어 방향키도 듣지 않으므로 aria-disabled를 쓴다. */}
            <button type="button" aria-disabled={index === 0} onClick={() => move(-1)} className={CONTROL}>이전</button>
            <button type="button" aria-disabled={index === photos.length - 1} onClick={() => move(1)} className={CONTROL}>다음</button>
          </div>
        )}
      </div>
    </dialog>
  );
}
