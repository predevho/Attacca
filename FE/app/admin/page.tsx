'use client';

import Link from 'next/link';
import { useEffect } from 'react';
import { useRouter } from 'next/navigation';
import { useLoad } from '@/lib/useLoad';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { AdminPageFrame } from '@/components/admin/AdminPageFrame';

const ADMIN_MENUS = [
  {
    href: '/admin/notices',
    title: '공지 관리',
    description: '공지와 운영 일정을 등록하고 관리합니다.',
  },
  {
    href: '/admin/verified-performers',
    title: '인증 심사',
    description: '인증 연주자 신청을 검토하고 처리합니다.',
  },
  {
    href: '/admin/nickname-changes',
    title: '닉네임 변경 심사',
    description: '인증 연주자가 신청한 새 닉네임을 확인합니다.',
  },
  {
    href: '/admin/reports',
    title: '신고 처리',
    description: '신고된 공연을 확인하고 숨기거나 되돌립니다.',
  },
] as const;

export default function AdminPage() {
  const router = useRouter();
  const { me, failed: identityFailed } = useRequireMe();

  // 읽지 못하면 수만 보이지 않는다.
  const isAdmin = me?.role === 'ADMIN';
  const { data: open } = useLoad<{ count: number }>(isAdmin ? '/api/bff/admin/reports/open/count' : null, '', me?.id);

  useEffect(() => {
    if (me && me.role !== 'ADMIN') router.push('/');
  }, [me, router]);

  if (identityFailed) return <AdminPageFrame title="관리"><div className="mt-6"><LoadFailed /></div></AdminPageFrame>;
  if (me?.role !== 'ADMIN') {
    return (
      <AdminPageFrame title="관리" className="text-sm text-ink-faint">
        권한을 확인하는 중...
      </AdminPageFrame>
    );
  }

  return (
    <AdminPageFrame title="관리" description="운영 업무를 선택하고 처리합니다.">
      <nav aria-label="관리 메뉴" className="mt-6 divide-y divide-line border-b border-line">
        {ADMIN_MENUS.map((menu) => (
          <Link
            key={menu.href}
            href={menu.href}
            className="group grid grid-cols-[minmax(0,1fr)_auto] items-center gap-4 px-1 py-5 transition-colors hover:bg-surface-muted focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus sm:px-3"
          >
            <span className="min-w-0">
              <span className="block font-semibold">
                {menu.title}
                {menu.href === '/admin/reports' && !!open?.count && <span className="ml-2 text-danger">{open.count}건</span>}
              </span>
              <span className="mt-1 block text-sm text-ink-muted">{menu.description}</span>
            </span>
            <span aria-hidden="true" className="text-ink-faint transition-transform group-hover:translate-x-0.5">→</span>
          </Link>
        ))}
      </nav>
    </AdminPageFrame>
  );
}
