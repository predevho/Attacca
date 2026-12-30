import Link from 'next/link';
import { AuthorBadge } from '@/components/feed/AuthorBadge';
import { payText, regionText } from '@/lib/recruitment/conditions';
import { deadlineLabel } from '@/lib/recruitment/deadline';
import { partSummary } from '@/lib/recruitment/instruments';
import type { InstrumentOption, PublicPosting } from '@/lib/recruitment/types';

type PostingRowProps = {
  posting: PublicPosting;
  options: InstrumentOption[];
  now: Date;
  /** 목록에서 고른 파트. 파트가 많아 줄여 쓸 때도 이 파트는 맨 앞에 보인다. */
  selectedPart?: string;
  /** 제목의 단계. 이미 h2가 있는 칸 안에서는 h3을 쓴다. */
  heading?: 'h2' | 'h3';
  /** 이 화면을 떠나 상세로 갈 때 부른다. 새 탭으로 열 때는 부르지 않는다. */
  onOpen?: (postingId: number) => void;
};

/** 구인 목록의 한 줄. 지원할지 정하는 데 필요한 순서(파트·마감 → 제목 → 보수·지역)로 보여준다. */
export function PostingRow({ posting, options, now, selectedPart, heading: Heading = 'h2', onOpen }: PostingRowProps) {
  const deadline = deadlineLabel(posting.deadline, posting.closed, now);
  const place = regionText(posting);
  // 인원이 다 차면 남은 날짜는 지원할 사람에게 뜻이 없다.
  const filled = posting.full && !deadline.ended;

  return (
    <li data-item-id={posting.id} className="relative border-t border-line py-4 hover:bg-surface-muted/50">
      {/* 좁은 화면에서 파트가 길면 마감이 다음 줄로 내려간다. 마감 글자 자체는 끊지 않는다. */}
      <div className="flex flex-wrap items-baseline justify-between gap-x-4 text-sm">
        <p className={`font-semibold ${deadline.ended || filled ? 'text-ink-muted' : 'text-brand'}`}>
          {partSummary(posting.parts, options, selectedPart)}
        </p>
        <p className={`whitespace-nowrap font-semibold tabular-nums ${deadline.urgent && !filled ? 'text-danger' : 'text-ink-muted'}`}>
          {filled ? '모집 완료' : deadline.text}
        </p>
      </div>
      <Heading className={`mt-1 text-[17px] font-semibold leading-snug ${deadline.ended ? 'text-ink-muted' : ''}`}>
        {/* 줄 전체를 누를 수 있게 하되 링크는 제목 하나다. 새 탭 열기와 주소 복사가 그대로 된다. */}
        <Link href={`/recruitments/${posting.id}`} onNavigate={() => onOpen?.(posting.id)} className="after:absolute after:inset-0">{posting.title}</Link>
      </Heading>
      <p className="mt-1 text-sm text-ink-muted">
        <span className={posting.payType || posting.fee ? 'font-semibold text-ink' : ''}>{payText(posting)}</span>
        {place && ` · ${place}`}
      </p>
      <p className="mt-1 text-[13px] text-ink-faint"><AuthorBadge author={posting.author} /></p>
    </li>
  );
}
