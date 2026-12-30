'use client';

import { useState, useSyncExternalStore } from 'react';
// 공연 제목용 명조(OFL, public/licenses). 공연 화면과 홈에서만 불러온다.
import '@fontsource/noto-serif-kr/600.css';
import { HomeIntro } from '@/components/home/HomeIntro';
import { HomePerformances } from '@/components/home/HomePerformances';
import { HomePostings } from '@/components/home/HomePostings';
import { HomePosts } from '@/components/home/HomePosts';
import { MemberUpdates } from '@/components/home/MemberUpdates';
import { calendarPath, MonthCalendar, type Month } from '@/components/home/MonthCalendar';
import { PinnedNotices } from '@/components/home/PinnedNotices';
import { PageContainer } from '@/components/layout/PageContainer';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { SectionFailed } from '@/components/ui/SectionFailed';
import type { CursorPage, Me } from '@/lib/feed/types';
import type { CalendarEntry, PageResponse, PostSort, PublicNotice, PublicPerformance, PublicPost } from '@/lib/home/types';
import type { PublicPosting } from '@/lib/recruitment/types';
import { kstToday } from '@/lib/time/kst';
import { useLoad } from '@/lib/useLoad';
import { useNow } from '@/lib/useNow';

const noSubscription = () => () => {};

/**
 * 홈. 비회원도 본다. 칸마다 따로 읽어 하나가 실패하거나 늦어도 나머지는 보인다.
 * 회원에게만 보이는 칸은 회원인 것을 확인한 뒤에 읽는다.
 */
export default function HomePage() {
  const identity = useLoad<Me>('/api/bff/me/identity');
  const me = identity.data;
  // 로그인하지 않은 것(401)만 비회원으로 본다. 서버 오류는 비회원이라는 뜻이 아니다.
  const isGuest = identity.status === 'failed' && identity.code === 401;
  const identityFailed = identity.status === 'failed' && !isGuest;
  const now = useNow();
  // 이 화면은 미리 만들어 두므로 날짜가 든 달력은 브라우저에서 그린다. 만든 날의 달력이 잠깐 보이지 않게 한다.
  const inBrowser = useSyncExternalStore(noSubscription, () => true, () => false);
  const [sort, setSort] = useState<PostSort>('LATEST');
  // 사용자가 달을 옮기기 전에는 오늘이 든 달을 따라간다.
  const [movedTo, setMovedTo] = useState<Month | null>(null);
  const today = kstToday(now);
  const shown = movedTo ?? today;

  const notices = useLoad<PageResponse<PublicNotice>>('/api/bff/public/notices?scope=PINNED&size=5');
  // 날이 바뀌면 다시 읽는다. 켜 둔 사이 끝난 공연이 다가오는 공연으로 남지 않게 한다.
  const upcoming = useLoad<CursorPage<PublicPerformance, string>>('/api/bff/public/performances?scope=UPCOMING&size=4', `${today.month}-${today.day}`);
  const posts = useLoad<PageResponse<PublicPost>>(`/api/bff/public/feed/posts?sort=${sort}&size=4`);
  const postings = useLoad<CursorPage<PublicPosting, string>>('/api/bff/public/recruitments?scope=OPEN&size=3');
  const calendar = useLoad<CalendarEntry[]>(calendarPath(shown));
  const sections = [notices, upcoming, postings, posts, calendar];
  // 회원이면 자기 대화는 살아 있을 수 있으므로 칸마다 알린다.
  const nothingLoaded = (isGuest || identityFailed) && sections.every((section) => section.status === 'failed');

  function retryAll() {
    sections.forEach((section) => section.retry());
    if (identityFailed) identity.retry();
  }

  return (
    <PageContainer className="pb-10 pt-4 md:pt-8">
      <HomeIntro me={me} now={now} />
      {nothingLoaded ? (
        // 서버에 닿지 못한 것이므로 칸마다 단추를 늘어놓지 않는다.
        <div className="mt-6"><LoadFailed onRetry={retryAll} /></div>
      ) : (
        <>
          {/* 공지는 거의 늘 있으므로 불러오는 동안 한 줄 자리를 잡아 둔다. */}
          {notices.status === 'loading' && <div aria-hidden="true" className="mt-3 h-11 rounded-lg bg-surface-muted" />}
          {notices.data && <PinnedNotices notices={notices.data.content} />}
          {notices.status === 'failed' && <SectionFailed what="공지" onRetry={notices.retry} />}
          {/* 첫 열은 minmax(0,1fr)여야 한다. 1fr이면 긴 제목이 열을 넓혀 달력을 화면 밖으로 민다. */}
          <div className="mt-6 grid grid-cols-1 items-start gap-x-12 gap-y-10 lg:grid-cols-[minmax(0,1fr)_20rem]">
            <div className="flex min-w-0 flex-col gap-10">
              <HomePerformances upcoming={upcoming} now={now} />
              {me && <MemberUpdates me={me} now={now} />}
              <HomePostings postings={postings} now={now} />
              {identityFailed && <SectionFailed what="회원 정보" onRetry={identity.retry} />}
              <HomePosts posts={posts} sort={sort} onSort={setSort} isGuest={isGuest} now={now} />
            </div>
            <div id="schedule" className="min-h-96 scroll-mt-4">
              {inBrowser && <MonthCalendar shown={shown} calendar={calendar} now={now} onMove={setMovedTo} />}
            </div>
          </div>
        </>
      )}
    </PageContainer>
  );
}
