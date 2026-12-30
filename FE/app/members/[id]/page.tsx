'use client';

import { useEffect } from 'react';
import Link from 'next/link';
import { useParams } from 'next/navigation';
import { MemberActions } from '@/components/block/MemberActions';
import { PageContainer } from '@/components/layout/PageContainer';
import { BackLink } from '@/components/ui/BackLink';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { ProfileIntro } from '@/features/profile/components/ProfileIntro';
import type { MemberProfile } from '@/features/profile/model/profile';
import { authHref } from '@/lib/auth/authHref';
import type { Me } from '@/lib/feed/types';
import { useLoad } from '@/lib/useLoad';

const ACTION = 'mt-6 inline-flex min-h-11 items-center rounded-lg border border-line px-4 text-sm font-semibold';

/** 다른 회원의 프로필. 공개에 동의한 인증 연주자는 비회원도 볼 수 있다. */
export default function MemberPage() {
  const { id } = useParams<{ id: string }>();
  const identity = useLoad<Me>('/api/bff/me/identity');
  // 누구인지 확인하지 못했으면 비회원으로 보고 공개된 프로필을 찾는다.
  const known = identity.status === 'ready' || identity.status === 'failed';
  const me = identity.data;
  const profile = useLoad<MemberProfile>(known ? `/api/bff/${me ? '' : 'public/'}members/${id}/profile` : null, '', me?.id);

  // 다른 계정으로 바뀌었다. 누구인지부터 다시 확인한다.
  const { retry: identifyAgain } = identity;
  const accountChanged = profile.code === 409;
  useEffect(() => { if (accountChanged) identifyAgain(); }, [accountChanged, identifyAgain]);

  function action(member: MemberProfile) {
    if (me) {
      return me.id === member.id
        ? <Link href="/profile" className={ACTION}>내 프로필 관리</Link>
        : (
          <div className="mt-6 flex flex-wrap items-center gap-2">
            <MemberActions key={`${me.id}:${member.id}`} memberId={member.id} nickname={member.nickname} account={me.id} onAccountChanged={identifyAgain} />
          </div>
        );
    }
    // 로그인하면 이 프로필로 돌아온다. 팔로우는 돌아와서 직접 누른다.
    return identity.code === 401 && <Link href={authHref('/login', `/members/${id}`)} className={ACTION}>로그인하고 팔로우</Link>;
  }

  function content() {
    if (profile.status === 'failed') {
      if (profile.code !== 404) return <LoadFailed onRetry={profile.retry} />;
      // 로그인한 회원일 수도 있다. 비회원으로 단정하고 로그인을 권하지 않는다.
      if (identity.status === 'failed' && identity.code !== 401) return <LoadFailed onRetry={identity.retry} />;
      return (
        <div className="py-10 text-center text-ink-muted">
          <p>볼 수 없는 프로필입니다.</p>
          {!me && (
            <>
              <p className="mt-1 text-sm">로그인한 회원에게만 보이는 프로필일 수 있습니다.</p>
              <Link href={authHref('/login', `/members/${id}`)} className={`${ACTION} text-ink`}>로그인</Link>
            </>
          )}
        </div>
      );
    }
    if (!profile.data) return <ListSkeleton rows={3} />;
    const member = profile.data;
    const names = member.instruments.map(({ label }) => label).join(' · ');
    return (
      <ProfileIntro label={`${member.nickname} 님의 소개`} member={member} bio={member.bio}
        parts={names && <p className="mt-1 text-ink-muted">{names}</p>}
        emptyText={names || member.bio?.trim() ? null : '아직 소개를 적지 않았습니다.'}>
        {action(member)}
      </ProfileIntro>
    );
  }

  return (
    <PageContainer width="narrow" className="pb-10 pt-2 md:pt-6">
      <BackLink href="/" anyPage>뒤로</BackLink>
      <div className="mt-3">{content()}</div>
    </PageContainer>
  );
}
