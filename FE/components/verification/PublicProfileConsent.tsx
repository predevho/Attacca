'use client';

import { useState } from 'react';
import Link from 'next/link';
import { Button } from '@/components/ui/Button';
import { postBff } from '@/lib/api';
import { failureMessage } from '@/lib/failureMessage';
import type { Application } from '@/lib/verification/types';

/** 인증된 회원의 프로필 공개 상태. 관리자가 직접 지정한 회원은 여기서 동의해야 공개된다. */
export function PublicProfileConsent({ memberId, application, onAgreed }: { memberId: number; application: Application; onAgreed: (next: Application) => void }) {
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function agree() {
    setPending(true);
    setError(null);
    const r = await postBff<Application>(
      `/api/bff/verified-performers/applications/${application.id}/public-profile-consent`, undefined, memberId);
    setPending(false);
    if (r.ok && r.data) onAgreed(r.data);
    else setError(failureMessage(r, '공개하지 못했습니다. 다시 시도해 주세요.'));
  }

  return (
    <section aria-labelledby="public-profile-heading">
      <h2 id="public-profile-heading" className="text-lg font-bold">프로필 공개</h2>
      {application.agreedPublicProfile ? (
        <>
          <p className="mt-1 text-ink-muted">로그인하지 않은 사람도 내 프로필을 볼 수 있습니다.</p>
          <Link href={`/members/${application.memberId}`} className="mt-1 inline-flex min-h-11 items-center font-semibold underline underline-offset-4">공개된 프로필 보기</Link>
        </>
      ) : (
        <>
          <p className="mt-1 text-ink-muted">지금은 로그인한 회원만 내 프로필을 볼 수 있습니다. 동의하면 사진, 악기, 소개가 로그인하지 않은 사람에게도 보입니다.</p>
          {error && <p role="alert" className="mt-3 text-sm text-danger">{error}</p>}
          <Button type="button" variant="secondary" loading={pending} onClick={() => void agree()} className="mt-3 min-h-11 px-4">동의하고 공개</Button>
        </>
      )}
    </section>
  );
}
