'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { useParams } from 'next/navigation';
import { AuthorBadge } from '@/components/feed/AuthorBadge';
import { AttachmentList } from '@/components/files/AttachmentList';
import { PageContainer } from '@/components/layout/PageContainer';
import { ApplicantSection } from '@/components/recruitment/ApplicantSection';
import { ApplySection } from '@/components/recruitment/ApplySection';
import { GuestApply } from '@/components/recruitment/GuestApply';
import { BackLink } from '@/components/ui/BackLink';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { MemberLink } from '@/components/ui/MemberLink';
import { deleteBff, getBff, postBff } from '@/lib/api';
import { canDelete, canEdit } from '@/lib/feed/logic';
import type { Me } from '@/lib/feed/types';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import { payText } from '@/lib/recruitment/conditions';
import { deadlineLabel } from '@/lib/recruitment/deadline';
import { labelOf, partProgress, sortParts } from '@/lib/recruitment/instruments';
import { useInstrumentOptions } from '@/lib/recruitment/useInstrumentOptions';
import type { PublicPosting } from '@/lib/recruitment/types';
import { fullDateTime } from '@/lib/time/kst';
import { useLoad } from '@/lib/useLoad';
import { useNow } from '@/lib/useNow';

const MANAGE = 'inline-flex min-h-11 items-center px-2 text-sm text-ink-muted hover:text-ink disabled:opacity-50';

function Condition({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="grid grid-cols-[4.5rem_1fr] gap-3 py-2.5">
      <dt className="text-ink-faint">{label}</dt>
      <dd className="min-w-0">{children}</dd>
    </div>
  );
}

export default function RecruitmentDetailPage() {
  const moveTo = useMoveFromHere();
  const { id } = useParams<{ id: string }>();
  const now = useNow();
  const identity = useLoad<Me>('/api/bff/me/identity');
  // 보는 사이 로그인이 끝났다.
  const [signedOut, setSignedOut] = useState(false);
  // 로그인하지 않은 것(401)만 비회원으로 본다. 서버 오류를 비회원으로 보면 작성자에게도 지원 버튼이 나온다.
  const isGuest = signedOut || (identity.status === 'failed' && identity.code === 401);
  const identityFailed = identity.status === 'failed' && !isGuest;
  const me = isGuest ? null : identity.data;
  const identified = isGuest || me !== null;
  const [posting, setPosting] = useState<PublicPosting | null>(null);
  const [problem, setProblem] = useState<'missing' | 'failed' | null>(null);
  const { options } = useInstrumentOptions();
  const [error, setError] = useState<string | null>(null);
  // 진행 중인 관리 동작. 연타로 같은 요청이 두 번 나가는 것을 막는다.
  const [pending, setPending] = useState<'close' | 'remove' | null>(null);

  // 가장 나중에 시작한 조회만 반영한다. 화면을 떠나도 올려서 늦은 응답을 버린다.
  const versionRef = useRef(0);

  /** 공고를 읽는다. 지금 상태를 확인하지 못했으면 false. */
  const loadPosting = useCallback((): Promise<boolean> => {
    const version = ++versionRef.current;
    return getBff<PublicPosting>(`/api/bff${isGuest ? '/public' : ''}/recruitments/${id}`).then((r) => {
      if (version !== versionRef.current) return false;
      if (r.ok && r.data) { setPosting(r.data); setProblem(null); }
      else if (r.status === 401) { setPosting(null); setSignedOut(true); } // 회원만 보는 작성자 번호가 남지 않게 비우고 비회원으로 다시 읽는다
      else setProblem(r.status === 404 ? 'missing' : 'failed');
      return r.ok || r.status === 404;
    });
  }, [id, isGuest]);

  // 회원과 비회원은 읽는 주소가 다르다. 누구인지 안 뒤에 읽는다.
  useEffect(() => {
    if (!identified) return;
    void loadPosting();
    return () => { versionRef.current += 1; };
  }, [identified, loadPosting]);

  async function close() {
    if (!posting || !me || pending) return;
    if (!window.confirm('모집을 마감하시겠습니까? 마감하면 더 이상 지원을 받지 않습니다.')) return;
    setPending('close');
    setError(null);
    const r = await postBff(`/api/bff/recruitments/${posting.id}/close`, undefined, me.id);
    setPending(null);
    if (r.ok) {
      setPosting((current) => current && { ...current, closed: true });
      void loadPosting(); // 마감 전에 시작한 조회가 늦게 와서 되돌리지 못하게 새로 읽는다
    } else setError(r.message ?? '마감하지 못했습니다. 다시 시도해 주세요.');
  }

  async function remove() {
    if (!posting || !me || pending) return;
    if (!window.confirm('이 공고를 삭제하시겠습니까? 삭제하면 되돌릴 수 없습니다.')) return;
    setPending('remove');
    setError(null);
    const r = await deleteBff(`/api/bff/recruitments/${posting.id}`, me.id);
    if (r.ok) { moveTo('/recruitments'); return; } // 목록으로 떠나므로 그대로 잠가 둔다
    setPending(null);
    setError(r.message ?? '삭제하지 못했습니다. 다시 시도해 주세요.');
  }

  const back = <BackLink href="/recruitments">구인</BackLink>;

  // 지원 뒤 공고를 다시 읽다가 실패한 경우에는 이미 보이는 공고를 치우지 않는다.
  if (identityFailed || (problem === 'failed' && !posting)) {
    return <PageContainer width="narrow" className="pt-2 md:pt-6">{back}<LoadFailed /></PageContainer>;
  }
  if (problem === 'missing') {
    return <PageContainer width="narrow" className="pt-2 md:pt-6">{back}<p className="py-10 text-center text-ink-muted">삭제되었거나 없는 공고입니다.</p></PageContainer>;
  }
  if (!posting) {
    return <PageContainer width="narrow" className="pt-2 md:pt-6">{back}<p role="status" className="py-10 text-center text-sm text-ink-faint">불러오는 중…</p></PageContainer>;
  }

  const deadline = deadlineLabel(posting.deadline, posting.closed, now);
  const parts = sortParts(posting.parts, options);
  const filled = posting.full && !deadline.ended;
  const isAuthor = canEdit(me, posting.author.id);

  return (
    <PageContainer width="narrow" aria-labelledby="recruitment-title" className="pt-2 md:pt-6">
      {back}
      <header className="mt-1">
        <p className={`text-sm font-semibold ${filled || deadline.ended ? 'text-ink-muted' : deadline.urgent ? 'text-danger' : 'text-brand'}`}>{filled ? '모집 완료' : deadline.text}</p>
        <h1 id="recruitment-title" className="mt-1 text-2xl font-bold leading-snug tracking-tight">{posting.title}</h1>
        <p className="mt-2 text-sm text-ink-muted"><MemberLink member={posting.author}><AuthorBadge author={posting.author} /></MemberLink></p>
      </header>

      {canDelete(me, posting.author.id) && (
        <div role="group" aria-label="공고 관리" className="-ml-2 mt-1 flex flex-wrap">
          {isAuthor && <Link href={`/recruitments/${posting.id}/edit`} className={MANAGE}>수정</Link>}
          {isAuthor && !deadline.ended && (
            <button type="button" onClick={close} disabled={pending !== null} className={MANAGE}>{pending === 'close' ? '마감 중…' : '모집 마감'}</button>
          )}
          <button type="button" onClick={remove} disabled={pending !== null} className={MANAGE}>{pending === 'remove' ? '삭제 중…' : '삭제'}</button>
        </div>
      )}
      {error && <p role="alert" className="mt-2 text-sm text-danger">{error}</p>}
      {/* 지원자에게는 지원 영역이 따로 알린다. */}
      {isAuthor && problem === 'failed' && (
        <p role="alert" className="mt-2 flex flex-wrap items-center gap-x-3 text-sm text-ink-muted">
          바뀐 모집 현황을 불러오지 못했습니다.
          <button type="button" onClick={() => void loadPosting()} className="min-h-11 font-semibold text-brand">다시 불러오기</button>
        </p>
      )}

      <dl aria-label="모집 조건" className="mt-4 divide-y divide-line border-y border-line text-[15px]">
        <Condition label="파트">
          <ul className="space-y-1">
            {parts.map((part) => (
              <li key={part.instrument} className="flex flex-wrap items-baseline justify-between gap-x-4">
                <span className="font-semibold">{labelOf(part.instrument, options)}</span>
                <span className="text-sm tabular-nums text-ink-muted">{partProgress(part)}</span>
              </li>
            ))}
          </ul>
        </Condition>
        <Condition label="보수">{payText(posting)}</Condition>
        {(posting.region || posting.location) && (
          <Condition label="지역">
            {posting.region?.name}
            {posting.location && <span className={posting.region ? 'block text-sm text-ink-muted' : ''}>{posting.location}</span>}
          </Condition>
        )}
        <Condition label="마감">{posting.deadline ? fullDateTime(posting.deadline) : '상시 모집'}</Condition>
      </dl>

      {posting.description && <p className="mt-5 whitespace-pre-wrap leading-relaxed">{posting.description}</p>}
      <AttachmentList attachments={posting.attachments} />

      {!me ? <GuestApply postingId={posting.id} ended={deadline.ended} full={posting.full} /> : isAuthor
        ? <ApplicantSection key={posting.id} posting={posting} options={options} account={me.id} refreshPosting={loadPosting} />
        : <ApplySection key={posting.id} postingId={posting.id} parts={parts} full={posting.full} options={options} account={me.id} ended={deadline.ended} refreshPosting={loadPosting} />}
    </PageContainer>
  );
}
