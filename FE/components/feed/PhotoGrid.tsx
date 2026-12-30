import type { AttachmentFile } from '@/lib/feed/types';

const MAX_CELLS = 4;
/** 서버가 사진 크기를 알려주지 않는다. 장수마다 비율을 정해 두어 사진이 도착해도 아래 글이 밀리지 않게 한다. */
const SHAPES: Record<number, string> = {
  1: 'aspect-[4/3]',
  2: 'aspect-[2/1] grid-cols-2',
  3: 'aspect-[4/3] grid-cols-2 grid-rows-2 [&>*:first-child]:row-span-2',
  4: 'aspect-[4/3] grid-cols-2 grid-rows-2',
};

export function photoLabel(nickname: string, index: number, total: number): string {
  return `${nickname} 님이 올린 사진${total > 1 ? ` ${index + 1}/${total}` : ''}`;
}

type PhotoGridProps = {
  photos: AttachmentFile[];
  nickname: string;
  /** 사진을 하나씩 눌러 크게 볼 수 있게 한다. 목록에서는 글 전체가 링크라서 주지 않는다. */
  onOpen?: (index: number) => void;
};

/** 글에 붙은 사진 묶음. 네 장까지 보이고 나머지는 마지막 칸에 "+n"으로 알린다. */
export function PhotoGrid({ photos, nickname, onOpen }: PhotoGridProps) {
  if (photos.length === 0) return null;
  const shown = photos.slice(0, MAX_CELLS);
  const rest = photos.length - shown.length;

  return (
    <span className={`mt-2.5 grid max-w-[34rem] gap-0.5 overflow-hidden rounded-lg ${SHAPES[shown.length]}`}>
      {shown.map((photo, i) => {
        const cell = 'relative block min-h-0 min-w-0 overflow-hidden bg-surface-muted';
        const content = (
          <>
            <img src={photo.url} alt={photoLabel(nickname, i, photos.length)} loading="lazy" className="absolute inset-0 size-full object-cover" />
            {rest > 0 && i === MAX_CELLS - 1 && (
              <span className="absolute inset-0 grid place-items-center bg-scrim/60 text-xl font-semibold text-on-scrim">+{rest}</span>
            )}
          </>
        );
        return onOpen
          ? <button key={photo.id} type="button" aria-label={`${photoLabel(nickname, i, photos.length)} 크게 보기`} onClick={() => onOpen(i)} className={`${cell} focus-visible:-outline-offset-2`}>{content}</button>
          : <span key={photo.id} className={cell}>{content}</span>;
      })}
    </span>
  );
}
