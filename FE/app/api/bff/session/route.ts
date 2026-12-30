import { cookies } from 'next/headers';
import { bffDataJson } from '@/lib/server/bffProxy';
import { reissue } from '@/lib/server/session';

/** 토큰을 다시 받는다. `lib/api.ts`가 401을 받았을 때만 부른다. */
export async function POST() {
  return bffDataJson(await reissue(await cookies()));
}
