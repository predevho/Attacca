import { proxyPublic } from '@/lib/server/bffProxy';

/** 악기 선택지. 비회원도 구인 목록을 파트로 거를 수 있어야 한다. */
export const GET = () => proxyPublic('/api/v1/public/profile-options');
