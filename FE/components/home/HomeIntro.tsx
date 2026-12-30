import type { Me } from '@/lib/feed/types';
import { fullDate } from '@/lib/time/kst';

/**
 * 홈의 첫머리. 소개는 비회원에게 필요하므로 회원인 것이 확인되면 오늘 날짜로 바꾼다.
 * 높이를 미리 잡아 두어 바뀌어도 아래가 밀리지 않는다.
 */
export function HomeIntro({ me, now }: { me: Me | null; now: Date }) {
  return (
    <header>
      <h1 className="text-2xl font-bold tracking-tight">오늘의 공연과 소식</h1>
      <p className="mt-1 min-h-12 text-ink-muted sm:min-h-6">
        {me ? fullDate(now) : '공연을 알리고 함께 연주할 사람을 찾는, 클래식 연주자들의 자리입니다.'}
      </p>
    </header>
  );
}
