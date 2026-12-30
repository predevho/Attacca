import Link from 'next/link';
import type { ReactNode } from 'react';

export type LinkableMember = {
  /** 비회원에게 주는 응답에는 프로필을 공개한 인증 연주자만 id가 있다. */
  id?: number | null;
  /** false면 탈퇴했거나 신청한 회원이라 프로필을 열 수 없다. */
  hasProfile?: boolean;
};

type MemberLinkProps = {
  member: LinkableMember;
  /** 얼굴 사진처럼 바로 옆에 이름 링크가 있을 때 쓴다. 키보드와 화면 낭독기가 같은 링크를 두 번 만나지 않게 한다. */
  decorative?: boolean;
  onOpen?: () => void;
  children: ReactNode;
};

/** 회원의 프로필로 가는 링크. 볼 수 없는 프로필이면 링크 없이 내용만 보인다. */
export function MemberLink({ member, decorative = false, onOpen, children }: MemberLinkProps) {
  if (member.id == null || member.hasProfile === false) return <>{children}</>;
  return (
    <Link href={`/members/${member.id}`} onNavigate={onOpen} className={decorative ? 'self-start' : '-my-1.5 inline-flex py-1.5 hover:underline hover:underline-offset-4'}
      {...(decorative && { tabIndex: -1, 'aria-hidden': true })}>
      {children}
    </Link>
  );
}
