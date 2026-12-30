'use client';

import { useState } from 'react';
import Link from 'next/link';
import { PageContainer } from '@/components/layout/PageContainer';
import { BackLink } from '@/components/ui/BackLink';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { NicknameSection } from '@/features/profile/components/NicknameSection';
import { PasswordChangeForm } from '@/features/profile/components/PasswordChangeForm';
import { LoginDevices } from '@/features/profile/components/LoginDevices';
import { WithdrawSection } from '@/features/profile/components/WithdrawSection';
import { useRequireMe } from '@/lib/auth/useRequireMe';

export default function AccountPage() {
  const { me, failed } = useRequireMe();
  const [locked, setLocked] = useState(false);
  const [passwordChanges, setPasswordChanges] = useState(0); // 바꾸면 다른 기기가 로그아웃되므로 목록을 다시 읽는다
  const lock = { locked, setLocked };
  return (
    <PageContainer width="narrow" className="pb-10 pt-2 md:pt-6">
      <BackLink href="/profile">내 프로필</BackLink>
      <h1 className="mb-6 text-2xl font-bold tracking-tight">계정 설정</h1>
      {failed ? <LoadFailed /> : !me ? <ListSkeleton rows={3} /> : (
        <>
          <NicknameSection me={me} />
          <PasswordChangeForm {...lock} onChanged={() => setPasswordChanges((n) => n + 1)} />
          <LoginDevices {...lock} version={String(passwordChanges)} />
          <section className="mt-10 border-y border-line">
            <Link href="/profile/blocks" className="flex min-h-16 items-center justify-between gap-3 py-3">
              <span><span className="block font-semibold">차단한 회원</span> <span className="block text-sm text-ink-muted">목록을 보고 차단을 풉니다</span></span>
              <span aria-hidden="true" className="text-ink-faint">›</span>
            </Link>
          </section>
          <WithdrawSection me={me} {...lock} />
        </>
      )}
    </PageContainer>
  );
}
