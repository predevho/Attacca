export type Profile = {
  instruments: string[];
  bio: string | null;
  profileImageUrl: string | null;
};

export const MAX_INSTRUMENTS = 10;

/** 다른 회원의 프로필. 비회원에게도 나가므로 악기 이름이 함께 온다. */
export type MemberProfile = {
  id: number;
  nickname: string;
  verified: boolean;
  instruments: { code: string; label: string }[];
  bio: string | null;
  profileImageUrl: string | null;
};
