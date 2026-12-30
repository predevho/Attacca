import type { BffResult } from '@/lib/api';

/**
 * 쓰던 내용을 보낸 요청이 실패했을 때의 안내.
 * 로그인이 끝났어도(401) 화면을 옮기지 않는다. 옮기면 쓰던 내용이 사라진다.
 */
export function failureMessage(result: BffResult, fallback: string): string {
  if (result.status === 401) return '로그인이 끝났습니다. 새 탭에서 로그인한 뒤 여기서 다시 시도해 주세요.';
  return result.message ?? fallback;
}
