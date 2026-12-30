'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { PageContainer } from '@/components/layout/PageContainer';
import { BackLink } from '@/components/ui/BackLink';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { VerifiedMark } from '@/components/ui/VerifiedMark';
import { ApplyForm } from '@/components/verification/ApplyForm';
import { MyStatusCard } from '@/components/verification/MyStatusCard';
import { OwnershipCodeCard } from '@/components/verification/OwnershipCodeCard';
import { PublicProfileConsent } from '@/components/verification/PublicProfileConsent';
import { loginHref } from '@/lib/auth/loginHref';
import { getBff, postBff } from '@/lib/api';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import { failureMessage } from '@/lib/failureMessage';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import { canReapply, toApplyRequest } from '@/lib/verification/logic';
import type { Application, ApplyFormValues } from '@/lib/verification/types';

const MINE = '/api/bff/verified-performers/applications/me';

export default function VerifiedPerformerPage() {
  const moveTo = useMoveFromHere();
  const { me, failed: identityFailed } = useRequireMe();
  /** undefined는 아직 모름, null은 신청한 적 없음. 둘을 섞으면 이미 신청한 사람에게 새 신청서가 열린다. */
  const [application, setApplication] = useState<Application | null | undefined>(undefined);
  const [loadFailed, setLoadFailed] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const headingRef = useRef<HTMLHeadingElement | null>(null);
  const [justApplied, setJustApplied] = useState(false);

  // 다른 탭에서 계정을 바꿨으면 그 계정의 신청이 온다. 화면의 회원 번호를 보내 서버가 거절하게 한다.
  const load = useCallback((memberId: number) => getBff<Application | null>(MINE, memberId).then((r) => {
    if (r.status === 401) { moveTo(loginHref()); return; }
    setLoadFailed(!r.ok);
    if (r.ok) setApplication(r.data ?? null);
  }), [moveTo]);

  useEffect(() => { if (me) void load(me.id); }, [me, load]);
  // 신청서가 사라지므로 바뀐 상태를 읽을 수 있게 초점을 옮긴다.
  useEffect(() => { if (justApplied) headingRef.current?.focus(); }, [justApplied]);

  async function submit(values: ApplyFormValues) {
    if (!me) return;
    setSubmitting(true);
    setError(null);
    const sent = await postBff<Application>('/api/bff/verified-performers/applications', toApplyRequest(values), me.id);
    let active = sent.ok ? sent.data : undefined;
    let message = failureMessage(sent, '신청하지 못했습니다. 다시 시도해 주세요.');
    if (!active && sent.status !== 400 && sent.status !== 401) {
      // 답을 못 받았어도 접수됐을 수 있고, 다른 탭에서 이미 신청했을 수도 있다. 지금 상태를 확인한다.
      const now = await getBff<Application | null>(MINE, me.id);
      if (now.ok && now.data && !canReapply(now.data.status)) active = now.data;
      // 이미 접수됐다면 서버가 두 번째 신청을 거절하고, 그때 위에서 심사 중으로 바뀐다.
      if (!now.ok) message = failureMessage({ ...now, message: null }, '신청이 접수됐는지 확인하지 못했습니다. 잠시 후 다시 눌러 주세요. 이미 접수됐다면 심사 중으로 바뀝니다.');
    }
    setSubmitting(false);
    if (active) { setApplication(active); setJustApplied(true); }
    else setError(message);
  }

  // 안내를 바로 지워 다시 누를 수 없게 한다. 조회가 겹치면 늦은 답이 새 상태를 덮는다.
  function retryLoad() {
    setLoadFailed(false);
    if (me) void load(me.id);
  }

  function content() {
    if (identityFailed) return <LoadFailed />;
    if (loadFailed) return <LoadFailed message="신청 상태를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요." onRetry={retryLoad} />;
    if (application === undefined) return <ListSkeleton rows={2} />;
    const showForm = application === null || canReapply(application.status);
    return (
      <div className="flex flex-col gap-8">
        {application && <MyStatusCard application={application} headingRef={headingRef} showContent={!showForm} />}
        {me && application?.status === 'PENDING' && (
          <OwnershipCodeCard memberId={me.id} application={application} onRenewed={setApplication} onOutdated={() => void load(me.id)} />
        )}
        {me && application?.status === 'APPROVED' && <PublicProfileConsent memberId={me.id} application={application} onAgreed={setApplication} />}
        {showForm && (
          <ApplyForm initial={application ? { statement: application.statement ?? '', evidenceUrls: application.evidenceUrls } : undefined}
            submitting={submitting} submitLabel={application ? '다시 신청' : '신청'} submitError={error} onSubmit={submit} />
        )}
      </div>
    );
  }

  return (
    <PageContainer width="narrow" className="pb-10 pt-2 md:pt-6">
      <BackLink href="/profile">내 프로필</BackLink>
      <h1 className="text-2xl font-bold tracking-tight">인증 연주자</h1>
      <p className="mb-6 mt-2 text-ink-muted">연주 활동이 확인된 회원입니다. 승인되면 이름 옆에 <VerifiedMark /> 표시가 붙습니다.</p>
      {content()}
    </PageContainer>
  );
}
