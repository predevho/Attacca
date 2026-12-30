import { VerifiedMark } from '@/components/ui/VerifiedMark';

/**
 * 표시에 필요한 것만 받는다. 회원 id를 요구하지 않는 이유는 공개 응답에 id가
 * 없기 때문이다(PublicMemberDisplay) — 공개 화면에서도 같은 배지를 쓴다.
 */
// id는 있어도 되고 없어도 된다 — 이 배지는 쓰지 않는다.
type Displayable = { id?: number | null; nickname: string; verified: boolean };

/** `strong`은 사람이 먼저 보여야 하는 피드에서 쓴다. */
export function AuthorBadge({ author, strong = false }: { author: Displayable; strong?: boolean }) {
  return (
    <span className="inline-flex items-center gap-1">
      <span className={strong ? 'font-semibold' : 'font-medium'}>{author.nickname}</span>
      {author.verified && <VerifiedMark />}
    </span>
  );
}
