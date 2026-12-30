import type { ReactNode } from 'react';
import { Avatar } from '@/components/ui/Avatar';
import { VerifiedMark } from '@/components/ui/VerifiedMark';

type ProfileIntroProps = {
  label: string;
  member: { id: number; nickname: string; verified: boolean; profileImageUrl: string | null };
  /** 이름 아래 한 줄. 연주하는 악기. */
  parts: ReactNode;
  bio: string | null | undefined;
  /** 악기도 소개도 없을 때의 안내. */
  emptyText: string | null;
  children?: ReactNode;
};

/** 연주회 프로그램의 연주자 소개처럼 사진, 이름, 악기, 소개만 차례로 보여 준다. */
export function ProfileIntro({ label, member, parts, bio, emptyText, children }: ProfileIntroProps) {
  return (
    <section aria-label={label}>
      <div className="flex items-center gap-4">
        <Avatar size="xl" member={member} />
        <div className="min-w-0">
          <h1 className="text-2xl font-bold tracking-tight wrap-anywhere">{member.nickname} {member.verified && <VerifiedMark />}</h1>
          {parts}
        </div>
      </div>
      {bio?.trim() && <p className="mt-5 whitespace-pre-wrap leading-relaxed wrap-anywhere">{bio.trim()}</p>}
      {emptyText && <p className="mt-5 text-ink-muted">{emptyText}</p>}
      {children}
    </section>
  );
}
