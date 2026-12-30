import { proxyPublic } from '@/lib/server/bffProxy';

export const GET = () => proxyPublic('/api/v1/public/recruitments/regions');
