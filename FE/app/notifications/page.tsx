'use client';

import Link from 'next/link';
import { PageContainer } from '@/components/layout/PageContainer';
import { NotificationList } from '@/components/notification/NotificationList';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { useRequireMe } from '@/lib/auth/useRequireMe';

export default function NotificationsPage() {
  const { me, failed } = useRequireMe();
  return (
    <PageContainer width="narrow" className="pb-8 pt-4 md:pt-8">
      <div className="mb-2 flex items-center justify-between gap-3">
        <h1 className="text-2xl font-bold tracking-tight">알림</h1>
        <Link href="/notifications/settings" className="inline-flex min-h-11 items-center text-sm font-semibold text-brand">메일 설정</Link>
      </div>
      {failed ? <LoadFailed /> : me ? <NotificationList key={me.id} account={me.id} /> : <ListSkeleton rows={4} />}
    </PageContainer>
  );
}
