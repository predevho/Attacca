import type { ReactNode } from 'react';
import Link from 'next/link';

type HomeSectionProps = { id: string; title: string; more?: { href: string; label: string }; extra?: ReactNode; children: ReactNode };

/** 홈의 한 칸. 제목과 전체 보기 링크의 자리를 맞춘다. */
export function HomeSection({ id, title, more, extra, children }: HomeSectionProps) {
  return (
    <section aria-labelledby={id}>
      <div className="flex min-h-11 items-center gap-4">
        <h2 id={id} className="mr-auto text-lg font-bold">{title}</h2>
        {extra}
        {more && <Link href={more.href} aria-label={`${title} ${more.label}`} className="inline-flex min-h-11 items-center text-sm text-ink-muted hover:text-ink">{more.label}</Link>}
      </div>
      {children}
    </section>
  );
}
