'use client';

import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { cameFrom, cameFromSite } from '@/lib/navigation/listReturn';

type BackLinkProps = {
  href: string;
  /** 여러 화면에서 들어오는 곳에 쓴다. 이 사이트의 어느 화면에서 왔든 그리로 돌아가고, 바로 들어왔을 때만 `href`로 간다. */
  anyPage?: boolean;
  children: string;
};

/** 목록으로 돌아가는 링크. 그 목록에서 왔으면 뒤로 가서 고른 조건과 보던 위치를 되살린다. */
export function BackLink({ href, anyPage = false, children }: BackLinkProps) {
  const router = useRouter();
  return (
    <Link
      href={href}
      onNavigate={(event) => {
        if (anyPage ? !cameFromSite() : !cameFrom(href)) return;
        event.preventDefault();
        router.back();
      }}
      className="inline-flex min-h-11 items-center text-sm text-ink-muted"
    >
      <span aria-hidden="true">‹&nbsp;</span>{children}
    </Link>
  );
}
