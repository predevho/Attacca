'use client';

import { useEffect, useState } from 'react';
import { useParams } from 'next/navigation';
import { AuthorBadge } from '@/components/feed/AuthorBadge';
import { PageContainer } from '@/components/layout/PageContainer';
import { PerformanceManage } from '@/components/performance/PerformanceManage';
import { CanceledNotice, HiddenNotice, ScheduleChangeNotice } from '@/components/performance/PerformanceNotices';
import { ReportForm } from '@/components/report/ReportForm';
import { BackLink } from '@/components/ui/BackLink';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { MemberLink } from '@/components/ui/MemberLink';
import { getBff } from '@/lib/api';
import type { Me } from '@/lib/feed/types';
import { countdown, performancePhase } from '@/lib/performance/schedule';
import type { Performance } from '@/lib/performance/types';
import { kstParts } from '@/lib/time/kst';
import { isHttpUrl } from '@/lib/url';
import { useNow } from '@/lib/useNow';

const WIDTH = 'pb-4 pt-2 md:pt-6';

/** 자유롭게 쓴 글. 줄바꿈은 그대로 두고 빈 줄에서만 문단을 나눈다. */
function Prose({ title, text }: { title: string; text: string }) {
  return (
    <section className="mt-7">
      <h2 className="mb-2 text-lg font-bold">{title}</h2>
      {text.trim().split(/\n\s*\n/).map((paragraph, i) => (
        <p key={i} className="mb-4 whitespace-pre-line leading-relaxed last:mb-0">{paragraph}</p>
      ))}
    </section>
  );
}

export default function PerformanceDetailPage() {
  const { id } = useParams<{ id: string }>();
  const now = useNow();
  // undefined = 아직 모름, null = 비회원이거나 확인하지 못함. 어느 경로로 읽을지 정한다.
  const [me, setMe] = useState<Me | null | undefined>(undefined);
  const [identityVersion, setIdentityVersion] = useState(0);
  const [performance, setPerformance] = useState<Performance | null>(null);
  const [problem, setProblem] = useState<'missing' | 'failed' | null>(null);
  const [posterFailed, setPosterFailed] = useState(false);
  const [justCanceled, setJustCanceled] = useState(false);

  // 실패해도 로그인으로 보내지 않는다. 이 화면은 비회원도 볼 수 있어야 한다.
  useEffect(() => {
    getBff<Me>('/api/bff/me/identity').then((r) => setMe(r.ok && r.data ? r.data : null));
  }, [identityVersion]);

  // 회원이면 인증 경로로 읽는다. 공개 응답에는 주최자의 회원 id가 없을 수 있어 본인에게도 관리 버튼을 띄울 수 없다.
  useEffect(() => {
    if (me === undefined) return;
    let left = false;
    const read = me ? getBff<Performance>(`/api/bff/performances/${id}`, me.id) : getBff<Performance>(`/api/bff/public/performances/${id}`);
    void read.then((r) => {
      if (left) return;
      if (r.ok && r.data) setPerformance(r.data);
      else if (me && r.status === 401) setMe(null); // 그사이 로그인이 끝났다. 관리 버튼 없이 비회원으로 다시 읽는다
      else if (me && r.status === 409) { setMe(undefined); setIdentityVersion((n) => n + 1); } // 다른 계정으로 바뀌었다. 누구인지부터 다시 확인한다
      else setProblem(r.status === 404 ? 'missing' : 'failed');
    });
    return () => { left = true; };
  }, [me, id]);

  const back = <BackLink href="/performances">공연</BackLink>;

  if (problem === 'failed') return <PageContainer width="narrow" className={WIDTH}>{back}<LoadFailed /></PageContainer>;
  if (problem === 'missing') {
    return <PageContainer width="narrow" className={WIDTH}>{back}<p className="py-10 text-center text-ink-muted">없거나 지금은 볼 수 없는 공연입니다.</p></PageContainer>;
  }
  if (!performance) {
    return <PageContainer width="narrow" className={WIDTH}>{back}<p role="status" className="py-10 text-center text-sm text-ink-faint">불러오는 중…</p></PageContainer>;
  }

  const { year, month, day, weekday, time } = kstParts(performance.performedAt);
  const phase = performancePhase(performance.performedAt, now);
  const { cancellation } = performance;
  const awaited = phase === 'upcoming' && !cancellation;
  const remaining = awaited ? countdown(performance.performedAt, now) : null;
  const poster = posterFailed ? null : performance.posterImageUrl;
  const link = performance.ticketUrl && isHttpUrl(performance.ticketUrl) ? performance.ticketUrl : null;
  const linkText = <>예매·안내 보기<span className="sr-only"> (새 창)</span><span aria-hidden="true">&nbsp;↗</span></>;

  return (
    <PageContainer width="narrow" aria-labelledby="performance-title" className={WIDTH}>
      {back}
      <div className={poster ? 'md:grid md:grid-cols-[17rem_1fr] md:grid-rows-[auto_1fr] md:gap-x-10' : ''}>
        <header className="mt-1 md:col-start-2">
          {performance.hiding && <HiddenNotice hiding={performance.hiding} />}
          {cancellation && <CanceledNotice cancellation={cancellation} focusOnShow={justCanceled} />}
          <p className="leading-none">
            <time dateTime={performance.performedAt} className="flex flex-wrap items-baseline gap-x-2 gap-y-2">
              <span className="text-sm text-ink-muted">{year}년</span>
              <span className={`font-title font-semibold tabular-nums ${cancellation ? 'text-ink-muted' : ''} ${poster ? 'text-4xl' : 'text-6xl'}`}>{month}월 {day}일</span>
              <span className="text-[17px]">{weekday}요일 {time}</span>
            </time>
          </p>
          {remaining && <p className={`mt-2 text-sm font-semibold ${remaining === '오늘' ? 'text-danger' : 'text-brand'}`}>{remaining}</p>}
          {!cancellation && phase === 'past' && <p className="mt-2 text-sm font-semibold text-ink-muted">지난 공연입니다.</p>}
          {!cancellation && phase === 'started' && <p className="mt-2 text-sm font-semibold text-ink-muted">시작 시각이 지났습니다.</p>}
          <h1 id="performance-title" className="mt-4 break-words font-title text-[26px] font-semibold leading-snug">{performance.title}</h1>
          <p className="mt-2">{performance.venue}</p>
          <p className="mt-1 text-sm text-ink-muted"><MemberLink member={performance.organizer}><AuthorBadge author={performance.organizer} /></MemberLink></p>
          <ScheduleChangeNotice performance={performance} now={now} />
          <PerformanceManage performance={performance} me={me ?? null} now={now}
            onCanceled={(canceled) => { setPerformance(canceled); setJustCanceled(true); }} />
        </header>

        {poster && (
          <div className="mt-5 md:col-start-1 md:row-span-2 md:row-start-1 md:mt-1">
            <img src={poster} alt={`${performance.title} 포스터`} onError={() => setPosterFailed(true)}
              className="mx-auto max-h-[60vh] max-w-full rounded md:sticky md:top-6 md:max-h-[80vh]" />
          </div>
        )}

        <div className="md:col-start-2">
          {(performance.ticketInfo || (performance.ticketUrl && !link) || (link && !awaited)) && (
            <dl className="mt-6 divide-y divide-line border-y border-line text-[15px]">
              {performance.ticketInfo && <Info label="관람료">{performance.ticketInfo}</Info>}
              {performance.ticketUrl && !link && <Info label="예매">{performance.ticketUrl}</Info>}
              {link && !awaited && (
                <Info label="안내"><a href={link} target="_blank" rel="noreferrer" className="font-semibold text-brand">{linkText}</a></Info>
              )}
            </dl>
          )}
          {performance.program && <Prose title="프로그램" text={performance.program} />}
          {performance.description && <Prose title="소개" text={performance.description} />}
          {me && me.id !== performance.organizer.id && !performance.hiding && (
            <ReportForm targetType="PERFORMANCE" targetId={performance.id} account={me.id} />
          )}
        </div>
      </div>

      {/* 구인의 지원 버튼처럼, 글이 길면 아래에 붙어 있다가 끝까지 내리면 제자리에 놓인다. */}
      {link && awaited && (
        <div data-bottom-bar className="sticky bottom-[calc(3.5rem+1px+env(safe-area-inset-bottom))] z-10 mt-6 bg-paper py-3 md:bottom-0">
          <a href={link} target="_blank" rel="noreferrer" className="flex min-h-12 items-center justify-center rounded-lg bg-ink font-semibold text-paper">{linkText}</a>
        </div>
      )}
    </PageContainer>
  );
}

function Info({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="grid grid-cols-[4.5rem_1fr] gap-3 py-2.5">
      <dt className="text-ink-faint">{label}</dt>
      <dd className="min-w-0 break-words">{children}</dd>
    </div>
  );
}
