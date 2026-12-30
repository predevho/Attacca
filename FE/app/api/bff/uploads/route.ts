import { proxyAuthed } from '@/lib/server/bffProxy';

/** 파일을 저장소에 직접 올릴 주소를 받는다. 파일 자체는 이 서버를 거치지 않는다. */
export async function POST(request: Request) {
  return proxyAuthed('/api/v1/uploads', { method: 'POST', body: await request.text() });
}
