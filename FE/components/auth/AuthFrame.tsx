import Link from 'next/link';
import type { ReactNode } from 'react';

/** 로그인·가입 화면의 틀. 가입 화면은 위쪽 메뉴를 감추므로 `brand`로 홈에 갈 길을 둔다. */
export function AuthFrame({ title, lead, brand = false, children }: { title: string; lead?: string; brand?: boolean; children: ReactNode }) {
  return (
    <main className={`mx-auto w-full max-w-sm px-4 pb-16 ${brand ? 'pt-4 md:pt-10' : 'pt-8 md:pt-16'}`}>
      {brand && <Link href="/" className="mb-6 inline-flex min-h-11 items-center text-xl font-bold tracking-tight">Attacca</Link>}
      <h1 className="text-2xl font-bold tracking-tight">{title}</h1>
      {lead && <p className="mt-2 text-ink-muted">{lead}</p>}
      <div className="mt-6">{children}</div>
    </main>
  );
}
