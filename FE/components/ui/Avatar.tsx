'use client';

import { useState } from 'react';

const TONES = ['bg-avatar-0 text-on-avatar-0', 'bg-avatar-1 text-on-avatar-1', 'bg-avatar-2 text-on-avatar-2', 'bg-avatar-3 text-on-avatar-3'];
const SIZES = { xs: 'size-6 text-[10px]', sm: 'size-8 text-[11px]', md: 'size-10 text-[13px]', lg: 'size-[50px] text-base', xl: 'size-20 text-2xl' };

type AvatarProps = {
  member: { id: number; nickname: string; profileImageUrl?: string | null };
  size?: keyof typeof SIZES;
};

/** 회원 얼굴. 사진이 없거나 불러오지 못하면 닉네임 두 글자(가장 작은 크기는 한 글자)를 쓴다. 색은 회원 id로 정해 닉네임이 바뀌어도 그대로다. */
export function Avatar({ member, size = 'md' }: AvatarProps) {
  // 실패한 주소를 기억한다. 사진을 바꿔 주소가 달라지면 다시 시도한다.
  const [failedUrl, setFailedUrl] = useState<string | null>(null);
  const url = member.profileImageUrl;

  // 이름이 바로 옆에 있으므로 화면 읽기 프로그램에는 읽히지 않게 한다.
  return (
    <span aria-hidden="true" className={`grid shrink-0 place-items-center overflow-hidden rounded-full font-semibold ${SIZES[size]} ${TONES[member.id % TONES.length]}`}>
      {url && url !== failedUrl
        ? <img src={url} alt="" loading="lazy" onError={() => setFailedUrl(url)} className="size-full object-cover" />
        : [...member.nickname].slice(0, size === 'xs' ? 1 : 2).join('')}
    </span>
  );
}
