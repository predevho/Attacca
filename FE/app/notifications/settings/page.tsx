'use client';

import { PageContainer } from '@/components/layout/PageContainer';
import { EmailSettings } from '@/components/notification/EmailSettings';
import { BackLink } from '@/components/ui/BackLink';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { useRequireMe } from '@/lib/auth/useRequireMe';

export default function NotificationSettingsPage() {
  const { me, failed } = useRequireMe();
  return (
    <PageContainer width="narrow" className="pb-8 pt-2 md:pt-6">
      <BackLink href="/notifications">알림</BackLink>
      <h1 className="text-2xl font-bold tracking-tight">메일 설정</h1>
      <p className="mb-5 mt-1 text-sm text-ink-muted">꺼도 사이트 안의 알림은 계속 받습니다. 새 지원은 메일 없이 사이트에서만 알려 드립니다.</p>
      {failed ? <LoadFailed /> : me ? <EmailSettings key={me.id} account={me.id} /> : <ListSkeleton rows={4} />}
    </PageContainer>
  );
}
