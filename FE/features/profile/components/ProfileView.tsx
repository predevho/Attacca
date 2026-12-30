import Link from 'next/link';
import type { ReactNode } from 'react';
import { SectionFailed } from '@/components/ui/SectionFailed';
import { ProfileIntro } from '@/features/profile/components/ProfileIntro';
import type { Profile } from '@/features/profile/model/profile';
import type { Me } from '@/lib/feed/types';
import type { useInstrumentOptions } from '@/lib/recruitment/useInstrumentOptions';

type ProfileViewProps = {
  me: Me;
  profile: Profile;
  instruments: ReturnType<typeof useInstrumentOptions>;
  /** 이름과 소개 아래에 놓을 버튼. */
  actions: ReactNode;
};

/** 내가 보는 내 프로필. */
export function ProfileView({ me, profile, instruments, actions }: ProfileViewProps) {
  const names = profile.instruments.map((code) => instruments.options.find((option) => option.code === code)?.label ?? code);

  return (
    <ProfileIntro label="내 소개" member={{ ...me, profileImageUrl: profile.profileImageUrl }} bio={profile.bio}
      // 이름을 받기 전에는 영어 코드가 잠깐 보이지 않게 자리만 잡아 둔다.
      parts={names.length > 0 && !instruments.retry && <p className="mt-1 min-h-6 text-ink-muted">{instruments.loaded && names.join(' · ')}</p>}
      emptyText={!profile.bio?.trim() && names.length === 0 ? '연주하는 악기와 소개를 아직 적지 않았습니다.' : null}>
      {names.length > 0 && instruments.retry && <div className="mt-4"><SectionFailed what="악기 이름" onRetry={instruments.retry} /></div>}
      {actions}
    </ProfileIntro>
  );
}

const LINKS = [
  { href: '/recruitments/applications/me', title: '내 지원', about: '지원한 공고와 결과' },
  { href: '/verified-performer', title: '인증 연주자', about: '신청과 심사 상태' },
  { href: '/profile/account', title: '계정 설정', about: '닉네임, 비밀번호, 로그인한 기기, 차단, 탈퇴' },
];

export function ProfileLinks() {
  return (
    <nav aria-label="내 활동과 설정" className="mt-10">
      <ul className="border-b border-line">
        {LINKS.map(({ href, title, about }) => (
          <li key={href} className="border-t border-line">
            <Link href={href} className="flex min-h-16 items-center justify-between gap-3 py-3">
              <span><span className="block font-semibold">{title}</span> <span className="block text-sm text-ink-muted">{about}</span></span>
              <span aria-hidden="true" className="text-ink-faint">›</span>
            </Link>
          </li>
        ))}
      </ul>
    </nav>
  );
}
