import Link from 'next/link';
import { authHref } from '@/lib/auth/authHref';

/** 비회원이 보는 지원 영역. 로그인하면 이 공고로 돌아온다. */
export function GuestApply({ postingId, ended, full }: { postingId: number; ended: boolean; full: boolean }) {
  if (ended || full) {
    return (
      <p className="mt-8 border-t border-line pt-5 text-sm text-ink-muted">
        {ended ? '마감된 공고입니다.' : '모집 인원이 모두 찼습니다.'}
      </p>
    );
  }
  return (
    <div data-bottom-bar className="sticky bottom-[calc(3.5rem+1px+env(safe-area-inset-bottom))] z-10 mt-8 bg-paper py-3 md:bottom-0">
      <Link href={authHref('/login', `/recruitments/${postingId}`)} className="flex min-h-12 items-center justify-center rounded-lg bg-ink font-semibold text-paper">
        로그인하고 지원하기
      </Link>
    </div>
  );
}
