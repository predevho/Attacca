'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { ApplyForm } from '@/components/recruitment/ApplyForm';
import { CancellationNotice } from '@/components/recruitment/CancellationNotice';
import { loginHref } from '@/lib/auth/loginHref';
import { getBff, postBff } from '@/lib/api';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import { labelOf } from '@/lib/recruitment/instruments';
import type { Application, InstrumentOption, PostingPart } from '@/lib/recruitment/types';

/** 이 공고에 내가 낸 지원. 아직 모르는 것과 확인에 실패한 것과 없는 것을 구분한다. */
type Mine = { state: 'loading' } | { state: 'failed' } | { state: 'ready'; application: Application | null };

type ApplySectionProps = {
  postingId: number;
  /** 화면에 보일 순서대로 세운 모집 파트. */
  parts: PostingPart[];
  /** 모든 파트의 인원이 찼다. */
  full: boolean;
  options: InstrumentOption[];
  account: number;
  ended: boolean;
  /** 서버가 지원을 거절했을 때(409) 공고를 다시 읽는다. 그사이 마감됐을 수 있다. 확인하지 못했으면 false. */
  refreshPosting: () => Promise<boolean>;
};

/**
 * 상세 화면 맨 아래의 지원 영역.
 *
 * 지원 버튼은 sticky다. 공고가 길면 화면 아래에 붙어 있다가, 끝까지 내리면 제자리에 놓인다.
 * sticky는 부모 안에서만 붙으므로 section을 `contents`로 두어 본문 전체를 부모로 삼는다.
 */
export function ApplySection({ postingId, parts, full, options, account, ended, refreshPosting }: ApplySectionProps) {
  const moveTo = useMoveFromHere();
  const [mine, setMine] = useState<Mine>({ state: 'loading' });
  const [open, setOpen] = useState(false);
  const [message, setMessage] = useState('');
  const [chosen, setChosen] = useState<string | null>(null);
  // 고르는 칸에서 직접 골랐다. 남은 파트가 하나여도 폼을 닫을 때까지 칸을 치우지 않아 초점을 잃지 않는다.
  const [picked, setPicked] = useState(false);
  // 지원은 됐지만 바뀐 지원 인원을 읽지 못했다.
  const [countsStale, setCountsStale] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  // 거절당한 뒤 지금 상태를 확인하지 못했다. 확인될 때까지 다시 보내지 못하게 한다.
  const [unconfirmed, setUnconfirmed] = useState(false);
  // 지원에 성공한 뒤 늦게 도착한 이전 조회가 "지원 안 함"으로 되돌리지 않게 한다.
  const versionRef = useRef(0);
  const sectionRef = useRef<HTMLElement | null>(null);
  const openButtonRef = useRef<HTMLButtonElement | null>(null);
  const resultRef = useRef<HTMLParagraphElement | null>(null);
  // 폼이 사라지면 초점을 옮길 곳.
  const focusNextRef = useRef<'result' | 'button' | null>(null);

  const path = `/api/bff/recruitments/${postingId}/applications`;

  /** 내 지원을 읽는다. 확인하지 못했으면 false. */
  const loadMine = useCallback((): Promise<boolean> => {
    const version = ++versionRef.current;
    return getBff<Application | null>(`${path}/me`, account).then((r) => {
      if (version !== versionRef.current) return false;
      if (r.ok) setMine({ state: 'ready', application: r.data ?? null });
      else if (r.status === 401) moveTo(loginHref());
      else setMine({ state: 'failed' });
      return r.ok;
    });
  }, [path, account, moveTo]);

  useEffect(() => {
    void loadMine();
    return () => { versionRef.current += 1; };
  }, [loadMine]);

  // 옮길 곳이 화면에 그려진 뒤에 초점을 옮긴다. 시간을 재서 옮기면 아직 없는 요소를 찾다가 초점을 잃는다.
  useEffect(() => {
    if (!focusNextRef.current || sectionRef.current?.querySelector('form')) return;
    const next = focusNextRef.current === 'result' ? resultRef.current : openButtonRef.current;
    if (!next) return;
    focusNextRef.current = null;
    next.focus();
  });

  // 파트가 하나면 고를 것이 없다. 하지만 한 번 고르거나 보낸 파트가 없어졌다면, 쓴 글이 다른 파트로 가지 않게 다시 고르게 한다.
  const mustChoose = parts.length > 1 || picked || (chosen !== null && parts[0]?.instrument !== chosen);
  const instrument = mustChoose
    ? parts.find((p) => p.instrument === chosen && !p.full)?.instrument ?? null
    : parts[0]?.instrument ?? null;

  /** 거절당한 뒤 내 지원과 공고를 다시 읽는다. 둘 다 끝날 때까지 폼은 잠겨 있다. */
  async function confirmState() {
    focusNextRef.current = 'result';
    setSubmitting(true);
    const [mineOk, postingOk] = await Promise.all([loadMine(), refreshPosting()]);
    setSubmitting(false);
    setUnconfirmed(!mineOk || !postingOk);
  }

  async function submit() {
    if (instrument === null) return;
    setChosen(instrument);
    setSubmitting(true);
    setError(null);
    const r = await postBff<Application>(path, { instrument, message }, account);
    if (r.ok) {
      versionRef.current += 1;
      focusNextRef.current = 'result';
      setSubmitting(false);
      setMine({ state: 'ready', application: r.data ?? null });
      setOpen(false);
      setMessage('');
      setChosen(null);
      setPicked(false);
      void refreshCounts();
      return;
    }
    if (r.status === 401) { moveTo(loginHref()); return; }
    // 쓰던 글은 남긴다. 409는 이미 지원함, 마감, 본인 공고가 모두 해당하므로 이유를 다시 확인한다.
    setError(r.message ?? '지원을 보내지 못했습니다. 다시 시도해 주세요.');
    if (r.status === 409) await confirmState();
    else setSubmitting(false);
  }

  /** 지원한 사람 수가 바뀌었으므로 공고를 다시 읽는다. */
  async function refreshCounts() {
    setCountsStale(!(await refreshPosting()));
  }

  function cancel() {
    setOpen(false);
    setPicked(false);
    setError(null);
    focusNextRef.current = 'button';
  }

  const application = mine.state === 'ready' ? mine.application : null;
  const active = application?.status === 'PENDING' || application?.status === 'ACCEPTED';
  const canApply = !ended && !full && !active && mine.state !== 'loading';

  const notice = (
    <>
      {error && <p role="alert" className="mt-2 text-sm text-danger">{error}</p>}
      {unconfirmed && (
        <p role="alert" className="flex flex-wrap items-center gap-x-3 text-sm text-ink-muted">
          지금 지원할 수 있는지 확인하지 못했습니다.
          <button type="button" onClick={confirmState} disabled={submitting} className={RECHECK}>다시 확인</button>
        </p>
      )}
    </>
  );

  return (
    <section ref={sectionRef} aria-label="지원" className="contents">
      <div className="mt-8 border-t border-line pt-3">
        {mine.state === 'loading' && !ended && <p role="status" className="py-2 text-sm text-ink-faint">지원 상태 확인 중…</p>}
        {mine.state === 'failed' && !unconfirmed && (
          <p role="alert" className="flex flex-wrap items-center gap-x-3 text-sm text-ink-muted">
            이미 지원했는지 확인하지 못했습니다.
            <button type="button" onClick={() => { setMine({ state: 'loading' }); void loadMine(); }} className={RECHECK}>다시 확인</button>
          </p>
        )}
        {application && (
          <p ref={resultRef} tabIndex={-1} className="flex flex-wrap items-center gap-x-3 text-sm">
            <span className={application.status === 'ACCEPTED' ? 'font-semibold text-success' : ''}>{MINE_TEXT[application.status]}</span>
            {parts.length > 1 && <span className="text-ink-muted">지원 파트: {labelOf(application.instrument, options)}</span>}
            <Link href="/recruitments/applications/me" className="inline-flex min-h-11 items-center font-semibold text-brand">내 지원 보기</Link>
          </p>
        )}
        {countsStale && (
          <p role="alert" className="flex flex-wrap items-center gap-x-3 text-sm text-ink-muted">
            바뀐 모집 현황을 불러오지 못했습니다.
            <button type="button" onClick={refreshCounts} className={RECHECK}>다시 불러오기</button>
          </p>
        )}
        {application?.cancellation && <CancellationNotice cancellation={application.cancellation} viewer="APPLICANT" />}
        {(ended || full) && !active && <p ref={application ? undefined : resultRef} tabIndex={-1} className="py-2 text-sm text-ink-muted">{ended ? '마감된 공고입니다.' : '모집 인원이 모두 찼습니다.'}</p>}
        {/* 폼을 닫아도 확인하지 못한 상태는 그대로이므로 안내를 남긴다. */}
        {canApply && !open && unconfirmed && notice}
        {canApply && open && (
          <ApplyForm parts={mustChoose ? parts : []} options={options} instrument={instrument} onChoose={(code) => { setChosen(code); setPicked(true); }} message={message} onChange={setMessage} submitting={submitting} blocked={unconfirmed} notice={notice} onSubmit={submit} onCancel={cancel} />
        )}
      </div>

      {canApply && !open && (
        <div data-bottom-bar className="sticky bottom-[calc(3.5rem+1px+env(safe-area-inset-bottom))] z-10 bg-paper py-3 md:bottom-0">
          <button
            ref={openButtonRef}
            type="button"
            onClick={() => setOpen(true)}
            className={`min-h-12 w-full rounded-lg font-semibold ${mine.state === 'failed' ? 'border border-line text-ink' : 'bg-ink text-paper'}`}
          >
            {application ? '다시 지원하기' : '지원하기'}
          </button>
        </div>
      )}
    </section>
  );
}

const RECHECK = 'min-h-11 font-semibold text-brand disabled:opacity-50';

const MINE_TEXT: Record<Application['status'], string> = {
  PENDING: '지원했습니다. 작성자의 답을 기다리고 있습니다.',
  ACCEPTED: '지원이 수락되었습니다.',
  REJECTED: '지난 지원은 거절되었습니다.',
  WITHDRAWN: '지난 지원은 철회했습니다.',
  CANCELED: '참여가 취소되었습니다.',
};
