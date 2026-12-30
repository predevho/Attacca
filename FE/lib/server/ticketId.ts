import 'server-only';
import { createHash } from 'node:crypto';

/**
 * 쿠키에 맡긴 티켓을 가리키는 값. 화면에 주어도 티켓을 알아낼 수 없다.
 * 두 탭에서 함께 진행하면 쿠키는 나중 것 하나만 남는다. 화면이 시작한 티켓이 맞는지 이것으로 확인한다.
 */
export function ticketIdOf(ticket: string): string {
  return createHash('sha256').update(ticket).digest('hex').slice(0, 16);
}
