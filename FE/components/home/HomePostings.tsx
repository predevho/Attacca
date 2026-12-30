import { HomeSection } from '@/components/home/HomeSection';
import { PostingRow } from '@/components/recruitment/PostingRow';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { SectionFailed } from '@/components/ui/SectionFailed';
import type { CursorPage } from '@/lib/feed/types';
import type { PublicPosting } from '@/lib/recruitment/types';
import { useInstrumentOptions } from '@/lib/recruitment/useInstrumentOptions';
import type { Load } from '@/lib/useLoad';

/** 새로 올라온 구인. 비회원도 본다. */
export function HomePostings({ postings, now }: { postings: Load<CursorPage<PublicPosting, string>>; now: Date }) {
  const { options } = useInstrumentOptions();
  return (
    <HomeSection id="postings-heading" title="새 구인" more={{ href: '/recruitments', label: '전체 보기' }}>
      {postings.status === 'loading' && <ListSkeleton rows={3} />}
      {postings.status === 'failed' && <SectionFailed what="구인" onRetry={postings.retry} />}
      {postings.data?.items.length === 0 && <p className="border-t border-line py-4 text-sm text-ink-muted">지금 모집 중인 구인이 없습니다.</p>}
      <ul>{postings.data?.items.map((posting) => <PostingRow key={posting.id} posting={posting} options={options} now={now} heading="h3" />)}</ul>
    </HomeSection>
  );
}
